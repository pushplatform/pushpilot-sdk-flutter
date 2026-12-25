package com.pushplatform.flutter

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.EventChannel
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.PluginRegistry
import com.pushplatform.sdk.NotificationDisplay
import com.pushplatform.sdk.PushPlatform
import com.pushplatform.sdk.PushPlatformDelegate
import com.pushplatform.sdk.Environment
import com.pushplatform.sdk.models.SdkError
import com.pushplatform.sdk.notifications.ParsedNotification
import com.pushplatform.sdk.core.UserManager
import com.pushplatform.sdk.utils.PermissionChecker
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/// Flutter plugin for Push Platform Android SDK
///
/// This plugin acts as a thin bridge between Flutter (Dart) and the native Android SDK.
/// All business logic, retry, deduplication, and token management happen in the Android SDK.
///
class FlutterPushPlatformPlugin : FlutterPlugin, ActivityAware, MethodChannel.MethodCallHandler,
    PluginRegistry.RequestPermissionsResultListener, PluginRegistry.NewIntentListener {

    private lateinit var context: Context
    private lateinit var sdk: PushPlatform
    private lateinit var methodChannel: MethodChannel
    private lateinit var pushEventChannel: EventChannel
    private lateinit var callEventChannel: EventChannel
    private lateinit var stateEventChannel: EventChannel
    private lateinit var openedEventChannel: EventChannel
    private lateinit var willDisplayEventChannel: EventChannel
    private lateinit var tokenEventChannel: EventChannel

    private val pendingEvents = mutableMapOf<String, MutableList<Any?>>()
    private var pushEventSink: EventChannel.EventSink? = null
        set(value) { field = value; if (value != null) flush("push", value) }
    private var callEventSink: EventChannel.EventSink? = null
        set(value) { field = value; if (value != null) flush("call", value) }
    private var stateEventSink: EventChannel.EventSink? = null
        set(value) { field = value; if (value != null) flush("state", value) }
    private var openedEventSink: EventChannel.EventSink? = null
        set(value) { field = value; if (value != null) flush("opened", value) }
    private var willDisplayEventSink: EventChannel.EventSink? = null
    private var tokenEventSink: EventChannel.EventSink? = null
        set(value) { field = value; if (value != null) flush("token", value) }
    private val pendingDisplays = ConcurrentHashMap<String, NotificationDisplay>()
    @Volatile private var willDisplayObserved = false

    private var activity: Activity? = null
    private var activityBinding: ActivityPluginBinding? = null
    private var pendingPermissionResult: MethodChannel.Result? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    // FlutterPlugin

    override fun onAttachedToEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        context = binding.applicationContext
        sdk = PushPlatform.getInstance()

        methodChannel = MethodChannel(binding.binaryMessenger, "com.pushplatform/sdk")
        pushEventChannel = EventChannel(binding.binaryMessenger, "com.pushplatform/push_events")
        callEventChannel = EventChannel(binding.binaryMessenger, "com.pushplatform/call_events")
        stateEventChannel = EventChannel(binding.binaryMessenger, "com.pushplatform/state_events")
        openedEventChannel = EventChannel(binding.binaryMessenger, "com.pushplatform/notification_opened")
        willDisplayEventChannel = EventChannel(binding.binaryMessenger, "com.pushplatform/notification_will_display")
        tokenEventChannel = EventChannel(binding.binaryMessenger, "com.pushplatform/token_events")

        methodChannel.setMethodCallHandler(this)
        pushEventChannel.setStreamHandler(PushEventStreamHandler(this))
        callEventChannel.setStreamHandler(CallEventStreamHandler(this))
        stateEventChannel.setStreamHandler(StateEventStreamHandler(this))
        openedEventChannel.setStreamHandler(OpenedEventStreamHandler(this))
        willDisplayEventChannel.setStreamHandler(WillDisplayEventStreamHandler(this))
        tokenEventChannel.setStreamHandler(TokenEventStreamHandler(this))

        // Set delegate to receive SDK callbacks
        sdk.delegate = DelegateImpl(this)
    }

    override fun onDetachedFromEngine(binding: FlutterPlugin.FlutterPluginBinding) {
        pendingPermissionResult?.error("DETACHED", "Flutter engine detached", null)
        pendingPermissionResult = null
        methodChannel.setMethodCallHandler(null)
        pushEventChannel.setStreamHandler(null)
        callEventChannel.setStreamHandler(null)
        stateEventChannel.setStreamHandler(null)
        openedEventChannel.setStreamHandler(null)
        willDisplayEventChannel.setStreamHandler(null)
        tokenEventChannel.setStreamHandler(null)
        sdk.delegate = null
    }

    // ActivityAware

    override fun onNewIntent(intent: Intent): Boolean {
        val handled = sdk.handleNotificationIntent(intent)
        if (handled) activity?.intent = intent
        return handled
    }

    override fun onAttachedToActivity(binding: ActivityPluginBinding) {
        activityBinding = binding
        activity = binding.activity
        binding.addRequestPermissionsResultListener(this)
        binding.addOnNewIntentListener(this)
        sdk.handleNotificationIntent(binding.activity.intent)
    }

    override fun onDetachedFromActivityForConfigChanges() {
        activityBinding?.removeRequestPermissionsResultListener(this)
        activityBinding?.removeOnNewIntentListener(this)
        activityBinding = null
        activity = null
    }

    override fun onReattachedToActivityForConfigChanges(binding: ActivityPluginBinding) {
        onAttachedToActivity(binding)
    }

    override fun onDetachedFromActivity() {
        activityBinding?.removeRequestPermissionsResultListener(this)
        activityBinding?.removeOnNewIntentListener(this)
        activityBinding = null
        pendingPermissionResult?.error("NO_ACTIVITY", "Activity detached", null)
        pendingPermissionResult = null
        activity = null
    }

    // MethodChannel.MethodCallHandler

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "initialize" -> handleInitialize(call, result)
            "requestPermissions" -> handleRequestPermissions(result)
            "login" -> handleLogin(call, result)
            "logout" -> handleLogout(result)
            "getDeviceId" -> result.success(sdk.getInstallationId())
            "getDeviceToken" -> result.success(sdk.getDeviceToken())
            "getPermissionStatus" -> result.success(permissionStatus())
            "setNotificationWillDisplayObserved" -> {
                willDisplayObserved = call.arguments as? Boolean ?: false
                result.success(null)
            }
            "completeNotificationDisplay" -> {
                completeDisplay(call)
                result.success(null)
            }
            "getUserId" -> result.success(null) // SDK doesn't expose current user ID
            else -> result.notImplemented()
        }
    }

    // MethodCall handlers

    private fun handleInitialize(call: MethodCall, result: MethodChannel.Result) {
        val args = call.arguments as? Map<*, *>
        if (args == null) {
            result.error("INVALID_ARGUMENTS", "Arguments must be a map", null)
            return
        }

        val applicationId = args["applicationId"] as? String
        if (applicationId.isNullOrBlank()) {
            result.error("INVALID_ARGUMENTS", "applicationId is required", null)
            return
        }
        val debugMode = args["debugMode"] as? Boolean ?: false
        val foregroundBannerFallback = when (val raw = args["foregroundBannerFallback"]) {
            null -> 0.0
            is Number -> raw.toDouble()
            else -> {
                result.error("INVALID_ARGUMENTS", "foregroundBannerFallback must be a non-negative number of seconds", null)
                return
            }
        }
        if (!foregroundBannerFallback.isFinite() || foregroundBannerFallback < 0) {
            result.error("INVALID_ARGUMENTS", "foregroundBannerFallback must be a non-negative number of seconds", null)
            return
        }
        val environment = when ((args["environment"] as? String)?.lowercase()) {
            null -> null
            "production" -> Environment.PRODUCTION
            "development", "sandbox" -> Environment.DEVELOPMENT
            else -> {
                result.error("INVALID_ARGUMENTS", "Invalid environment. Use 'production' or 'development'.", null)
                return
            }
        }

        try {
            sdk.setDiagnosticWrapper("flutter_android", "2.0.6")
            sdk.initialize(
                context,
                PushPlatform.InitializeOptions(
                    applicationId = applicationId,
                    url = args["url"] as? String,
                    environment = environment,
                    debugMode = debugMode,
                    foregroundBannerFallback = foregroundBannerFallback
                )
            ) { configurationResult ->
                mainHandler.post {
                    configurationResult.fold(
                        onSuccess = { result.success(null) },
                        onFailure = { error ->
                            stateEventSink?.success(mapOf("state" to "error", "code" to
                                if (error is SdkError) mapSdkErrorCode(error) else "CONFIGURATION_FAILED"))
                            result.error(
                                if (error is SdkError) mapSdkErrorCode(error) else "CONFIGURATION_FAILED",
                                "PushPilot initialization failed", null
                            )
                        }
                    )
                }
            }
        } catch (e: Exception) {
            result.error("CONFIGURATION_FAILED", e.message ?: "Unknown error", null)
        }
    }

    private fun handleRequestPermissions(result: MethodChannel.Result) {
        if (!sdk.isConfigured()) {
            result.error("NOT_INITIALIZED", "SDK not initialized. Call initialize() first.", null)
            return
        }

        val act = activity
        if (act == null) {
            result.error("NO_ACTIVITY", "Activity not available", null)
            return
        }

        // Check if already granted
        if (sdk.hasNotificationPermission()) {
            stateEventSink?.success("permissionsGranted")
            result.success(true)
            return
        }

        if (pendingPermissionResult != null) {
            result.error("PERMISSION_REQUEST_IN_PROGRESS", "A permission request is already pending", null)
            return
        }
        pendingPermissionResult = result
        sdk.requestNotificationPermission(act)
    }

    private fun handleLogin(call: MethodCall, result: MethodChannel.Result) {
        if (!sdk.isConfigured()) {
            result.error("NOT_INITIALIZED", "SDK not initialized. Call initialize() first.", null)
            return
        }

        val args = call.arguments as? Map<*, *>
        if (args == null) {
            result.error("INVALID_ARGUMENTS", "Arguments must be a map", null)
            return
        }

        val userId = args["userId"] as? String
        if (userId == null) {
            result.error("INVALID_ARGUMENTS", "Missing required argument: userId", null)
            return
        }

        @Suppress("UNCHECKED_CAST")
        val metadata = args["metadata"] as? Map<String, Any?>
        sdk.login(userId, metadata) { loginResult ->
            mainHandler.post {
                when (loginResult) {
                    is UserManager.Result.Success -> {
                        stateEventSink?.success("loggedIn")
                        result.success(sdk.getInstallationId())
                    }
                    is UserManager.Result.Failure -> {
                        result.error(
                            mapSdkErrorCode(loginResult.error),
                            loginResult.error.message,
                            null
                        )
                    }
                }
            }
        }
    }

    private fun handleLogout(result: MethodChannel.Result) {
        if (!sdk.isConfigured()) {
            result.error("NOT_INITIALIZED", "SDK not initialized. Call initialize() first.", null)
            return
        }

        sdk.logout { logoutResult ->
            mainHandler.post {
                when (logoutResult) {
                    is UserManager.Result.Success -> {
                        stateEventSink?.success("loggedOut")
                        result.success(null)
                    }
                    is UserManager.Result.Failure -> {
                        result.error(
                            mapSdkErrorCode(logoutResult.error),
                            logoutResult.error.message,
                            null
                        )
                    }
                }
            }
        }
    }

    // PluginRegistry.RequestPermissionsResultListener

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ): Boolean {
        if (requestCode != PermissionChecker.REQUEST_CODE_NOTIFICATION_PERMISSION) return false
        sdk.onRequestPermissionsResult(requestCode, grantResults)
        return true
    }

    // Event serialization

    private fun permissionStatus(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || sdk.hasNotificationPermission()) return "granted"
        val act = activity
        if (act != null && act.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) return "denied"
        return "not-determined"
    }

    private fun completeDisplay(call: MethodCall) {
        val args = call.arguments as? Map<*, *> ?: return
        val id = args["id"] as? String ?: return
        val event = pendingDisplays.remove(id) ?: return
        if (args["prevented"] == true) event.preventDefault()
        event.finish()
    }

    private fun serializeNotification(notification: ParsedNotification): Map<String, Any?> {
        return mapOf(
            "messageId" to (notification.eventId ?: "notification"),
            "notificationId" to notification.notificationId,
            "title" to notification.title,
            "body" to notification.body,
            "data" to notification.customData,
            "type" to if (notification.title == null && notification.body == null) "silent" else "normal",
            "receivedAt" to System.currentTimeMillis()
        )
    }

    private fun serializeCallInfo(notification: ParsedNotification): Map<String, Any?> {
        return mapOf(
            "callId" to notification.callId,
            "callerId" to (notification.customData["callerId"] ?: ""),
            "callerName" to notification.title,
            "metadata" to notification.customData,
            "receivedAt" to System.currentTimeMillis()
        )
    }

    // Error code mapping

    private fun mapSdkErrorCode(error: SdkError): String {
        return when (error) {
            is SdkError.NotConfigured -> "NOT_INITIALIZED"
            is SdkError.NetworkError -> "NETWORK_ERROR"
            is SdkError.ApiError -> "API_ERROR"
            is SdkError.InvalidToken -> "INVALID_TOKEN"
            is SdkError.MaxRetriesExceeded -> "MAX_RETRIES_EXCEEDED"
            is SdkError.StorageError -> "STORAGE_ERROR"
        }
    }

    // Delegate Implementation

    private fun sink(name: String): EventChannel.EventSink? = when(name) {
        "push" -> pushEventSink
        "call" -> callEventSink
        "state" -> stateEventSink
        "opened" -> openedEventSink
        "token" -> tokenEventSink
        else -> null
    }
    private fun emit(name: String, value: Any?) {
        val target = sink(name)
        if (target != null) target.success(value)
        else {
            val events = pendingEvents.getOrPut(name) { mutableListOf() }
            if (events.size >= 100) events.removeAt(0)
            events.add(value)
        }
    }
    private fun flush(name: String, sink: EventChannel.EventSink) {
        pendingEvents.remove(name).orEmpty().forEach { sink.success(it) }
    }

    private class DelegateImpl(private val plugin: FlutterPushPlatformPlugin) : PushPlatformDelegate {
        override fun didInitialize(installationId: String) {
            plugin.mainHandler.post { plugin.emit("state", "initialized") }
        }

        override fun didUpdateFcmToken() {
            plugin.mainHandler.post {
                plugin.emit("state", "registered")
                plugin.sdk.getDeviceToken()?.let { plugin.emit("token", it) }
            }
        }

        override fun didUpdateDeviceToken(token: String) {
            plugin.mainHandler.post { plugin.emit("token", token) }
        }

        override fun notificationWillDisplay(event: NotificationDisplay) {
            if (!plugin.willDisplayObserved || plugin.willDisplayEventSink == null) return
            val id = UUID.randomUUID().toString()
            plugin.pendingDisplays[id] = event
            event.deferDecision()
            plugin.mainHandler.post {
                plugin.willDisplayEventSink?.success(mapOf(
                    "id" to id,
                    "notification" to plugin.serializeNotification(event.notification)
                ))
            }
        }

        override fun didOpenNotification(notification: ParsedNotification) {
            plugin.mainHandler.post {
                plugin.emit("opened", plugin.serializeNotification(notification))
            }
        }

        override fun didFailToRegisterFcmToken(error: SdkError) {
            plugin.mainHandler.post { plugin.emit("state", mapOf("state" to "error", "code" to plugin.mapSdkErrorCode(error))) }
        }

        override fun didReceiveNotification(notification: ParsedNotification, isInForeground: Boolean) {
            plugin.mainHandler.post {
                plugin.emit("push", plugin.serializeNotification(notification))
                if (notification.callId != null) plugin.emit("call", plugin.serializeCallInfo(notification))
            }
        }

        override fun onNotificationPermissionResult(granted: Boolean) {
            plugin.mainHandler.post {
                if (granted) {
                    plugin.emit("state", "permissionsGranted")
                } else {
                    plugin.emit("state", "permissionsDenied")
                }
                plugin.pendingPermissionResult?.success(granted)
                plugin.pendingPermissionResult = null
            }
        }
    }

    // Event Stream Handlers

    private class PushEventStreamHandler(private val plugin: FlutterPushPlatformPlugin) :
        EventChannel.StreamHandler {
        override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
            plugin.pushEventSink = events
        }

        override fun onCancel(arguments: Any?) {
            plugin.pushEventSink = null
        }
    }

    private class CallEventStreamHandler(private val plugin: FlutterPushPlatformPlugin) :
        EventChannel.StreamHandler {
        override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
            plugin.callEventSink = events
        }

        override fun onCancel(arguments: Any?) {
            plugin.callEventSink = null
        }
    }

    private class OpenedEventStreamHandler(private val plugin: FlutterPushPlatformPlugin) :
        EventChannel.StreamHandler {
        override fun onListen(arguments: Any?, events: EventChannel.EventSink?) { plugin.openedEventSink = events }
        override fun onCancel(arguments: Any?) { plugin.openedEventSink = null }
    }

    private class WillDisplayEventStreamHandler(private val plugin: FlutterPushPlatformPlugin) :
        EventChannel.StreamHandler {
        override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
            plugin.willDisplayEventSink = events
            plugin.willDisplayObserved = true
        }
        override fun onCancel(arguments: Any?) {
            plugin.willDisplayEventSink = null
            plugin.willDisplayObserved = false
        }
    }

    private class TokenEventStreamHandler(private val plugin: FlutterPushPlatformPlugin) :
        EventChannel.StreamHandler {
        override fun onListen(arguments: Any?, events: EventChannel.EventSink?) { plugin.tokenEventSink = events }
        override fun onCancel(arguments: Any?) { plugin.tokenEventSink = null }
    }

    private class StateEventStreamHandler(private val plugin: FlutterPushPlatformPlugin) :
        EventChannel.StreamHandler {
        override fun onListen(arguments: Any?, events: EventChannel.EventSink?) {
            plugin.stateEventSink = events
        }

        override fun onCancel(arguments: Any?) {
            plugin.stateEventSink = null
        }
    }
}
