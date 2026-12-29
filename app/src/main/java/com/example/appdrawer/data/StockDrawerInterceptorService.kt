package com.example.appdrawer.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Insets
import android.graphics.PixelFormat
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Choreographer
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.OnBackPressedCallback
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.appdrawer.MainActivity
import com.example.appdrawer.R
import com.example.appdrawer.ui.AppDrawerScreen
import com.example.appdrawer.ui.DrawerViewModel
import com.example.appdrawer.ui.theme.AppDrawerTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.roundToInt

data class AccessibilityNodeSnapshot(
    val viewIdResourceName: String?,
    val className: String?,
    val isVisibleToUser: Boolean,
    val isFocused: Boolean,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

data class StockDrawerTrackingSample(
    val isVisible: Boolean,
    val estimatedTopPx: Int,
    val isSettledOpen: Boolean,
)

object StockDrawerTracker {

    private val ALL_APPS_CONTAINER_IDS = setOf(
        "apps_view",
        "all_apps_view",
        "all_apps_container",
        "apps_container",
    )

    private val ALL_APPS_HEADER_IDS = setOf(
        "search_container_all_apps",
        "all_apps_header",
        "floating_header_view",
        "all_apps_tabs_view_pager",
    )

    private val ALL_APPS_LIST_IDS = setOf(
        "apps_list_view",
        "apps_list_view_work",
        "all_apps_recycler_view",
        "all_apps_list",
        "apps_grid",
        "apps_content",
        "apps_paged_view",
        "drawer_grid",
    )

    private val RECENTS_IDS = setOf(
        "overview_panel",
        "overview_actions_view",
        "recents_view",
    )

    internal val PIXEL_PRIMARY_QUERY_IDS = listOf(
        "overview_panel",
        "apps_view",
        "search_container_all_apps",
        "apps_list_view",
    )

    internal val PIXEL_FALLBACK_QUERY_IDS = listOf(
        "floating_header_view",
        "apps_list_view_work",
    )

    internal fun resourceEntryName(viewIdResourceName: String?): String? {
        if (viewIdResourceName.isNullOrBlank()) return null
        val entry = viewIdResourceName.substringAfter(":id/", missingDelimiterValue = "")
        return entry.ifBlank { null }?.lowercase(Locale.ROOT)
    }

    fun inspect(
        nodes: List<AccessibilityNodeSnapshot>,
        screenWidth: Int,
        screenHeight: Int,
        statusBarHeightPx: Int = 0,
    ): StockDrawerTrackingSample {
        val hidden = StockDrawerTrackingSample(
            isVisible = false,
            estimatedTopPx = screenHeight.coerceAtLeast(0),
            isSettledOpen = false,
        )
        if ((screenWidth <= 0) || (screenHeight <= 0) || nodes.isEmpty()) {
            return hidden
        }

        var containerTop: Int? = null
        var hasRisingContainer = false
        var headerTop: Int? = null
        var listTop: Int? = null
        var hasVisibleListOrHeader = false

        for (node in nodes) {
            if (!node.isVisibleToUser) continue
            val entryName = resourceEntryName(node.viewIdResourceName) ?: continue

            if ((entryName in RECENTS_IDS) && isSubstantiallyVisible(
                    node = node,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    minWidthFraction = 0.35f,
                    minHeightFraction = 0.20f,
                )
            ) {
                return hidden
            }

            if ((entryName in ALL_APPS_CONTAINER_IDS) &&
                isSubstantiallyVisible(
                    node = node,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    minWidthFraction = 0.50f,
                    minHeightFraction = 0.005f,
                ) &&
                (node.top < (screenHeight - 4))
            ) {
                val clamped = node.top.coerceIn(0, screenHeight)
                containerTop = containerTop?.let { minOf(it, clamped) } ?: clamped
                if (clamped > 0) {
                    hasRisingContainer = true
                }
            }

            if ((entryName in ALL_APPS_HEADER_IDS) &&
                isSubstantiallyVisible(
                    node = node,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    minWidthFraction = 0.45f,
                    minHeightFraction = 0.005f,
                ) &&
                (node.top < (screenHeight - 4))
            ) {
                hasVisibleListOrHeader = true
                val estimated = (node.top - statusBarHeightPx).coerceIn(0, screenHeight)
                headerTop = headerTop?.let { minOf(it, estimated) } ?: estimated
            }

            if ((entryName in ALL_APPS_LIST_IDS) &&
                isSubstantiallyVisible(
                    node = node,
                    screenWidth = screenWidth,
                    screenHeight = screenHeight,
                    minWidthFraction = 0.50f,
                    minHeightFraction = 0.01f,
                ) &&
                (node.top < (screenHeight - 4))
            ) {
                hasVisibleListOrHeader = true
                val headerAllowance = statusBarHeightPx + (screenHeight * 0.12f).roundToInt()
                val estimated = (node.top - headerAllowance).coerceIn(0, screenHeight)
                listTop = listTop?.let { minOf(it, estimated) } ?: estimated
            }
        }

        if (!hasVisibleListOrHeader && !hasRisingContainer) {
            return hidden
        }

        // Prefer containerTop when it actually tracks the rising drawer (guard against static top=0
        // containers when the inner list/header is still near the bottom of the screen).
        val innerEstimate = headerTop ?: listTop ?: screenHeight
        val bestTop = when {
            (containerTop != null) &&
                !((containerTop == 0) && (innerEstimate > (screenHeight * 0.55f))) -> containerTop

            headerTop != null -> headerTop
            listTop != null -> listTop
            else -> return hidden
        }

        val settledThresholdPx = when {
            containerTop != null -> (screenHeight * 0.14f).roundToInt()
            headerTop != null -> (screenHeight * 0.16f).roundToInt()
            else -> (screenHeight * 0.20f).roundToInt()
        }

        return StockDrawerTrackingSample(
            isVisible = true,
            estimatedTopPx = bestTop,
            isSettledOpen = bestTop <= settledThresholdPx,
        )
    }

    /**
     * Compensates for 1–2 frames of Accessibility IPC lag by applying a small top-cover margin
     * and projecting upward motion forward by [velocityLeadMs] so Pixel Launcher's rising search
     * bar and top icons stay tucked behind the opaque overlay.
     */
    fun computeOverlayTargetTopPx(
        estimatedTopPx: Int,
        upwardSpeedPxPerMs: Float,
        topCoverLeadPx: Float,
        velocityLeadMs: Float = 38f,
    ): Float {
        val velocityProjection = upwardSpeedPxPerMs.coerceAtLeast(0f) * velocityLeadMs
        return (estimatedTopPx - topCoverLeadPx - velocityProjection).coerceAtLeast(0f)
    }

    fun shouldCommitFastFlick(
        estimatedTopPx: Int,
        screenHeightPx: Int,
        upwardSpeedPxPerMs: Float,
        isFirstFrame: Boolean,
    ): Boolean {
        if (screenHeightPx <= 0) return false
        if (isFirstFrame && (estimatedTopPx <= (screenHeightPx * 0.62f))) return true
        return upwardSpeedPxPerMs >= 1.8f
    }

    private fun isSubstantiallyVisible(
        node: AccessibilityNodeSnapshot,
        screenWidth: Int,
        screenHeight: Int,
        minWidthFraction: Float,
        minHeightFraction: Float,
    ): Boolean {
        val visibleLeft = node.left.coerceIn(0, screenWidth)
        val visibleRight = node.right.coerceIn(0, screenWidth)
        val visibleTop = node.top.coerceIn(0, screenHeight)
        val visibleBottom = node.bottom.coerceIn(0, screenHeight)
        val visibleWidth = (visibleRight - visibleLeft).coerceAtLeast(0)
        val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(0)
        return (visibleWidth >= (screenWidth * minWidthFraction)) &&
            (visibleHeight >= (screenHeight * minHeightFraction))
    }
}

object StockDrawerInterceptorStore {
    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val userEnabled = AtomicBoolean(true)
    private val appDrawerActivityForeground = AtomicBoolean(false)

    @Volatile
    private var stateChangeListener: (() -> Unit)? = null

    internal fun setConnected(connected: Boolean) {
        _isConnected.value = connected
    }

    internal fun setStateChangeListener(listener: (() -> Unit)?) {
        stateChangeListener = listener
    }

    fun setUserEnabled(enabled: Boolean) {
        val changed = userEnabled.getAndSet(enabled) != enabled
        if (changed) {
            stateChangeListener?.invoke()
        }
    }

    internal fun isUserEnabled(): Boolean = userEnabled.get()

    fun setAppDrawerForeground(foreground: Boolean) {
        val changed = appDrawerActivityForeground.getAndSet(foreground) != foreground
        if (changed) {
            stateChangeListener?.invoke()
        }
    }

    internal fun isAppDrawerForeground(): Boolean = appDrawerActivityForeground.get()

    fun markAppDrawerDismissed() {
        appDrawerActivityForeground.set(false)
        stateChangeListener?.invoke()
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (_isConnected.value) return true
        val targetComponent = ComponentName(context, StockDrawerInterceptorService::class.java)
        val manager = context.getSystemService(AccessibilityManager::class.java)
        val enabledList = runCatching {
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        }.getOrNull()
        if (enabledList != null) {
            val matched = enabledList.any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                (serviceInfo.packageName == targetComponent.packageName) &&
                    (serviceInfo.name == targetComponent.className)
            }
            if (matched) return true
        }
        val flattened = targetComponent.flattenToString()
        val shortFlattened = targetComponent.flattenToShortString()
        val enabledSetting = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        return enabledSetting.split(':').any { entry ->
            entry.equals(flattened, ignoreCase = true) ||
                entry.equals(shortFlattened, ignoreCase = true)
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openOwnAppInfo(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

class StockDrawerInterceptorService : AccessibilityService() {

    private enum class OverlayState {
        HIDDEN,
        TRACKING,
        OPEN,
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val choreographer = Choreographer.getInstance()

    private var defaultLauncherPackage: String? = null
    private var lastLauncherLookupUptimeMs: Long = 0L

    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var overlayViewModel: DrawerViewModel? = null
    private var overlayContainer: OverlayContainerLayout? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var isOverlayAttached: Boolean = false
    private var isOverlayWarmupComplete: Boolean = false
    private var overlayState: OverlayState = OverlayState.HIDDEN
    private val externalOffsetYPxState = mutableFloatStateOf(0f)

    private var touchSensorView: View? = null
    private var isTouchSensorAttached: Boolean = false

    private var isFrameLoopRunning: Boolean = false
    private var watchUntilUptimeMs: Long = 0L
    private var suppressTriggerUntilUptimeMs: Long = 0L
    private var ignoreWindowLossUntilUptimeMs: Long = 0L
    private var consecutiveMissingFrames: Int = 0
    private var lastTrackedTopPx: Int = -1
    private var lastTrackedUptimeMs: Long = 0L
    private var stableTopFrameCount: Int = 0
    private var settleAnimator: ValueAnimator? = null
    private var isPackageReceiverRegistered: Boolean = false

    private val packageChangeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            overlayViewModel?.refreshApps(clearIcons = true)
        }
    }

    private val finishWarmupRunnable = Runnable {
        isOverlayWarmupComplete = true
        if (overlayState == OverlayState.HIDDEN) {
            syncHomePresence()
        }
    }

    private val syncHomePresenceRunnable = Runnable {
        syncHomePresence()
    }

    private val silentHomeCleanupRunnable = Runnable {
        if (overlayState == OverlayState.OPEN) {
            val now = SystemClock.uptimeMillis()
            suppressTriggerUntilUptimeMs = now + POST_HOME_SUPPRESS_MS
            ignoreWindowLossUntilUptimeMs = now + POST_HOME_WINDOW_LOSS_GRACE_MS
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    private val enableFocusAfterLockRunnable = Runnable {
        if (overlayState == OverlayState.OPEN) {
            setOverlayWindowFlags(OPEN_INTERACTIVE_FLAGS)
            overlayViewModel?.apply {
                refreshApps()
                refreshNotificationAccess()
                refreshAccessibilityAccess()
            }
        }
    }

    private val verifyFocusLossRunnable = Runnable {
        if ((overlayState == OverlayState.OPEN) &&
            (SystemClock.uptimeMillis() >= ignoreWindowLossUntilUptimeMs)
        ) {
            val container = overlayContainer
            if ((container != null) && !container.hasWindowFocus()) {
                dismissOverlay(parkGone = true)
            }
        }
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isFrameLoopRunning) return
            pollStockDrawerFrame()
            if (isFrameLoopRunning) {
                choreographer.postFrameCallback(this)
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        StockDrawerInterceptorStore.setConnected(connected = true)
        val settings = DrawerStorage(applicationContext).loadSettings()
        StockDrawerInterceptorStore.setUserEnabled(settings.replaceStockDrawer)
        configureLauncherPackageFilter()
        registerPackageReceiver()

        StockDrawerInterceptorStore.setStateChangeListener {
            mainHandler.post {
                if (!StockDrawerInterceptorStore.isUserEnabled() ||
                    StockDrawerInterceptorStore.isAppDrawerForeground()
                ) {
                    if (overlayState != OverlayState.HIDDEN) {
                        dismissOverlay(parkGone = true)
                    } else {
                        parkOverlayGone()
                    }
                    stopFrameLoop()
                    detachTouchSensor()
                } else {
                    syncHomePresence()
                }
            }
        }

        mainHandler.post {
            ensureOverlayPrewarmed()
            syncHomePresence()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        mainHandler.post {
            if (isOverlayAttached) {
                val wm = getSystemService(WindowManager::class.java)
                val container = overlayContainer
                val params = overlayParams
                if ((container != null) && (params != null)) {
                    runCatching { wm.updateViewLayout(container, params) }
                    container.updateSystemBarAppearance()
                    container.requestApplyInsets()
                }
            }
        }
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    override fun onInterrupt() {
        mainHandler.post {
            if (overlayState != OverlayState.HIDDEN) {
                dismissOverlay()
            }
            stopFrameLoop()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (!StockDrawerInterceptorStore.isUserEnabled() ||
            StockDrawerInterceptorStore.isAppDrawerForeground()
        ) {
            if (overlayState != OverlayState.HIDDEN) {
                dismissOverlay(parkGone = true)
            } else {
                parkOverlayGone()
            }
            stopFrameLoop()
            detachTouchSensor()
            return
        }

        val launcherPackage = resolveDefaultLauncherPackageCached() ?: return
        val eventPackage = event.packageName?.toString()

        if (overlayState == OverlayState.OPEN) {
            if (SystemClock.uptimeMillis() < ignoreWindowLossUntilUptimeMs) return
            val activePackage = rootInActiveWindow?.packageName?.toString()
            if ((activePackage != null) &&
                (activePackage != packageName) &&
                (activePackage != launcherPackage)
            ) {
                dismissOverlay(parkGone = true)
                return
            }
            if ((eventPackage == launcherPackage) && isRecentsActiveNow(launcherPackage)) {
                dismissOverlay(parkGone = true)
            }
            return
        }

        if ((eventPackage != null) && (eventPackage != launcherPackage)) {
            if (overlayState == OverlayState.TRACKING) {
                dismissOverlay(parkGone = true)
            } else {
                parkOverlayGone()
            }
            stopFrameLoop()
            detachTouchSensor()
            return
        }

        if (eventPackage == launcherPackage) {
            // Launcher event confirms we are on the home launcher; keep surface & sensor hot.
            warmHomeOverlayStandby()
            attachTouchSensor()
        } else {
            syncHomePresence()
        }

        if (SystemClock.uptimeMillis() < suppressTriggerUntilUptimeMs) return

        // Inspect immediately on launcher window/content changes and keep a brief frame loop alive
        // so we track the rising stock drawer frame-by-frame.
        startOrExtendFrameWatch(EVENT_WATCH_WINDOW_MS)
        pollStockDrawerFrame()
    }

    private fun registerPackageReceiver() {
        if (isPackageReceiverRegistered) return
        val packageFilter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                packageChangeReceiver,
                packageFilter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isPackageReceiverRegistered = true
        }
    }

    private fun teardown() {
        mainHandler.removeCallbacksAndMessages(null)
        stopFrameLoop()
        settleAnimator?.cancel()
        settleAnimator = null
        StockDrawerInterceptorStore.setStateChangeListener(null)
        detachTouchSensor()
        detachOverlay()
        if (isPackageReceiverRegistered) {
            runCatching { unregisterReceiver(packageChangeReceiver) }
            isPackageReceiverRegistered = false
        }
        StockDrawerInterceptorStore.setConnected(connected = false)
    }

    private fun ensureOverlayPrewarmed() {
        if (isOverlayAttached) return

        val themedContext = ContextThemeWrapper(this, R.style.Theme_AppDrawer)
        val lifecycleOwner = OverlayLifecycleOwner().also { overlayLifecycleOwner = it }
        val viewModel = DrawerViewModel(application).also { overlayViewModel = it }

        lifecycleOwner.onBackPressedDispatcher.addCallback(
            lifecycleOwner,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (overlayState != OverlayState.HIDDEN) {
                        dismissOverlay()
                    }
                }
            },
        )

        val container = OverlayContainerLayout(
            context = themedContext,
            onBackKey = { lifecycleOwner.onBackPressedDispatcher.onBackPressed() },
            onFocusChanged = { hasFocus ->
                if (!hasFocus && (overlayState == OverlayState.OPEN)) {
                    mainHandler.removeCallbacks(verifyFocusLossRunnable)
                    mainHandler.postDelayed(verifyFocusLossRunnable, FOCUS_LOSS_VERIFY_DELAY_MS)
                } else if (hasFocus) {
                    mainHandler.removeCallbacks(verifyFocusLossRunnable)
                }
            },
        ).also { overlayContainer = it }

        container.setViewTreeLifecycleOwner(lifecycleOwner)
        container.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        container.setViewTreeViewModelStoreOwner(lifecycleOwner)
        container.setViewTreeOnBackPressedDispatcherOwner(lifecycleOwner)

        val composeView = ComposeView(themedContext).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnLifecycleDestroyed(lifecycleOwner),
            )
            setContent {
                AppDrawerTheme {
                    AppDrawerScreen(
                        viewModel = viewModel,
                        inOverlayWindow = true,
                        externalOffsetYPxProvider = { externalOffsetYPxState.floatValue },
                        onDismissDrawer = { dismissOverlay(parkGone = false) },
                        onAppLaunched = { dismissOverlay(parkGone = true) },
                        onBeforeOpenExternalScreen = { dismissOverlay(parkGone = true) },
                        onExternalExportBackup = { openActivityForBackup(MainActivity.BACKUP_ACTION_EXPORT) },
                        onExternalImportBackup = { openActivityForBackup(MainActivity.BACKUP_ACTION_IMPORT) },
                    )
                }
            }
        }
        container.addView(
            composeView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )

        lifecycleOwner.onCreate()
        lifecycleOwner.onStart()
        lifecycleOwner.onResume()

        // Start invisible & alpha=0 for a brief 1-shot pre-warm so Compose lays out the grid once,
        // then switch to View.GONE for zero GPU/CPU cost until the user swipes up.
        container.alpha = 0f
        container.visibility = View.INVISIBLE

        val params = buildOverlayLayoutParams()
        overlayParams = params
        val wm = getSystemService(WindowManager::class.java)
        val attached = runCatching {
            wm.addView(container, params)
            true
        }.getOrDefault(false)

        isOverlayAttached = attached
        if (attached) {
            isOverlayWarmupComplete = false
            mainHandler.removeCallbacks(finishWarmupRunnable)
            mainHandler.postDelayed(finishWarmupRunnable, WARMUP_DURATION_MS)
        }
    }

    private fun detachOverlay() {
        val container = overlayContainer
        if (isOverlayAttached && (container != null)) {
            val wm = getSystemService(WindowManager::class.java)
            runCatching { wm.removeViewImmediate(container) }
        }
        isOverlayAttached = false
        overlayState = OverlayState.HIDDEN
        overlayLifecycleOwner?.onDestroy()
        overlayLifecycleOwner = null
        overlayViewModel = null
        overlayContainer = null
        overlayParams = null
    }

    private fun buildOverlayLayoutParams(): WindowManager.LayoutParams {
        @Suppress("DEPRECATION")
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            HIDDEN_OVERLAY_FLAGS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            fitInsetsTypes = 0
            isFitInsetsIgnoringVisibility = true
            layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun setOverlayWindowFlags(flags: Int) {
        val container = overlayContainer ?: return
        val params = overlayParams ?: return
        if (!isOverlayAttached) return
        if (params.flags == flags) return
        params.flags = flags
        val wm = getSystemService(WindowManager::class.java)
        runCatching { wm.updateViewLayout(container, params) }
    }

    private fun syncHomePresence() {
        if (!StockDrawerInterceptorStore.isUserEnabled() ||
            StockDrawerInterceptorStore.isAppDrawerForeground()
        ) {
            if (overlayState == OverlayState.HIDDEN) {
                parkOverlayGone()
            }
            detachTouchSensor()
            return
        }
        if (overlayState != OverlayState.HIDDEN) {
            detachTouchSensor()
            return
        }
        if (isLauncherWindowActive()) {
            warmHomeOverlayStandby()
            attachTouchSensor()
        } else {
            parkOverlayGone()
            detachTouchSensor()
        }
    }

    /**
     * Keeps the overlay Surface allocated and laid out at alpha=0 (NOT_TOUCHABLE | NOT_FOCUSABLE)
     * while sitting on the Home screen so revealing it on swipe-up happens in <1 frame with zero
     * SurfaceFlinger allocation delay. Whenever the user leaves the Home screen into any other app,
     * [parkOverlayGone] flips it to View.GONE so zero overlay obscures banking/permission dialogs.
     */
    private fun warmHomeOverlayStandby() {
        if (overlayState != OverlayState.HIDDEN) return
        ensureOverlayPrewarmed()
        val container = overlayContainer ?: return
        if (!isOverlayAttached) return
        setOverlayWindowFlags(HIDDEN_OVERLAY_FLAGS)
        container.alpha = 0f
        if (container.visibility != View.VISIBLE) {
            container.visibility = View.VISIBLE
            container.requestApplyInsets()
        }
        // Keep Compose Recomposer awake (STARTED) while idle on the Home screen so revealing on
        // swipe-up renders on the exact same frame with zero Recomposer wake-up lag.
        moveLifecycleToStarted()
    }

    private fun parkOverlayGone() {
        if (overlayState != OverlayState.HIDDEN) return
        val container = overlayContainer ?: return
        if (!isOverlayAttached) return
        setOverlayWindowFlags(HIDDEN_OVERLAY_FLAGS)
        container.alpha = 0f
        if (container.visibility != View.GONE) {
            container.visibility = View.GONE
        }
        moveLifecycleToStopped()
    }

    private fun attachTouchSensor() {
        if (isTouchSensorAttached) return
        val sensor = touchSensorView ?: HomeTouchSensorView(this) {
            if (!StockDrawerInterceptorStore.isUserEnabled() ||
                StockDrawerInterceptorStore.isAppDrawerForeground() ||
                (overlayState != OverlayState.HIDDEN)
            ) {
                return@HomeTouchSensorView
            }
            val launcherPackage = resolveDefaultLauncherPackageCached()
            if ((launcherPackage == null) || (findLauncherRootNode(launcherPackage) == null)) {
                parkOverlayGone()
                detachTouchSensor()
                return@HomeTouchSensorView
            }
            if (SystemClock.uptimeMillis() < suppressTriggerUntilUptimeMs) {
                return@HomeTouchSensorView
            }
            warmHomeOverlayStandby()
            startOrExtendFrameWatch(TOUCH_WATCH_WINDOW_MS)
            // Re-verify home presence shortly after a home-screen tap in case the user launched
            // another app from a home screen icon and we should park the standby overlay View.GONE.
            mainHandler.removeCallbacks(syncHomePresenceRunnable)
            mainHandler.postDelayed(syncHomePresenceRunnable, POST_TAP_HOME_RECHECK_MS)
        }.also { touchSensorView = it }

        val params = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }

        val wm = getSystemService(WindowManager::class.java)
        isTouchSensorAttached = runCatching {
            wm.addView(sensor, params)
            true
        }.getOrDefault(false)
    }

    private fun detachTouchSensor() {
        val sensor = touchSensorView ?: return
        if (!isTouchSensorAttached) return
        val wm = getSystemService(WindowManager::class.java)
        runCatching { wm.removeViewImmediate(sensor) }
        isTouchSensorAttached = false
    }

    private fun startOrExtendFrameWatch(durationMs: Long) {
        val target = SystemClock.uptimeMillis() + durationMs
        if (target > watchUntilUptimeMs) {
            watchUntilUptimeMs = target
        }
        if (!isFrameLoopRunning) {
            isFrameLoopRunning = true
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun stopFrameLoop() {
        if (!isFrameLoopRunning) return
        isFrameLoopRunning = false
        choreographer.removeFrameCallback(frameCallback)
    }

    private fun pollStockDrawerFrame() {
        val now = SystemClock.uptimeMillis()
        if (!StockDrawerInterceptorStore.isUserEnabled() ||
            StockDrawerInterceptorStore.isAppDrawerForeground() ||
            (overlayState == OverlayState.OPEN)
        ) {
            stopFrameLoop()
            return
        }

        if ((overlayState == OverlayState.HIDDEN) && (now > watchUntilUptimeMs)) {
            stopFrameLoop()
            return
        }

        val launcherPackage = resolveDefaultLauncherPackageCached()
        if (launcherPackage == null) {
            stopFrameLoop()
            return
        }

        val launcherRoot = findLauncherRootNode(launcherPackage)
        if (launcherRoot == null) {
            if (overlayState == OverlayState.TRACKING) {
                handleMissingTrackingFrame()
            } else {
                stopFrameLoop()
                parkOverlayGone()
                detachTouchSensor()
            }
            return
        }

        val wm = getSystemService(WindowManager::class.java)
        val metrics = wm.currentWindowMetrics
        val bounds = metrics.bounds
        val statusBarHeight = metrics.windowInsets
            .getInsets(WindowInsets.Type.statusBars())
            .top
        val snapshots = queryTrackingSnapshots(launcherRoot, launcherPackage)
        val sample = StockDrawerTracker.inspect(
            nodes = snapshots,
            screenWidth = bounds.width(),
            screenHeight = bounds.height(),
            statusBarHeightPx = statusBarHeight,
        )

        if (!sample.isVisible) {
            if (overlayState == OverlayState.TRACKING) {
                handleMissingTrackingFrame()
            }
            return
        }

        consecutiveMissingFrames = 0
        val topCoverLeadPx = TOP_COVER_LEAD_DP * resources.displayMetrics.density

        if (overlayState == OverlayState.HIDDEN) {
            if (now < suppressTriggerUntilUptimeMs) return
            val initialOffset = StockDrawerTracker.computeOverlayTargetTopPx(
                estimatedTopPx = sample.estimatedTopPx,
                upwardSpeedPxPerMs = 0f,
                topCoverLeadPx = topCoverLeadPx,
            )
            beginTrackingOverlay(sample, initialOffsetPx = initialOffset, nowMs = now)
            val fastCommit = StockDrawerTracker.shouldCommitFastFlick(
                estimatedTopPx = sample.estimatedTopPx,
                screenHeightPx = bounds.height(),
                upwardSpeedPxPerMs = 0f,
                isFirstFrame = true,
            )
            if (sample.isSettledOpen || fastCommit) {
                lockOverlayOpen(screenHeightPx = bounds.height())
            }
            return
        }

        // Currently TRACKING: project upward motion ahead of IPC lag so the stock drawer stays
        // covered behind our opaque overlay, and commit immediately on fast upward flicks.
        val dtMs = (now - lastTrackedUptimeMs).coerceAtLeast(1L).toFloat()
        val upwardSpeedPxPerMs = if (lastTrackedTopPx >= 0) {
            (lastTrackedTopPx - sample.estimatedTopPx).toFloat() / dtMs
        } else {
            0f
        }
        val predictedOffset = StockDrawerTracker.computeOverlayTargetTopPx(
            estimatedTopPx = sample.estimatedTopPx,
            upwardSpeedPxPerMs = upwardSpeedPxPerMs,
            topCoverLeadPx = topCoverLeadPx,
        )
        externalOffsetYPxState.floatValue = predictedOffset

        if ((lastTrackedTopPx >= 0) && (abs(sample.estimatedTopPx - lastTrackedTopPx) <= SETTLE_JITTER_PX)) {
            stableTopFrameCount++
        } else {
            stableTopFrameCount = 0
        }
        lastTrackedTopPx = sample.estimatedTopPx
        lastTrackedUptimeMs = now

        val fastCommit = StockDrawerTracker.shouldCommitFastFlick(
            estimatedTopPx = sample.estimatedTopPx,
            screenHeightPx = bounds.height(),
            upwardSpeedPxPerMs = upwardSpeedPxPerMs,
            isFirstFrame = false,
        )
        val settledByStability =
            (stableTopFrameCount >= STABLE_FRAMES_TO_LOCK) &&
                (sample.estimatedTopPx <= (bounds.height() * 0.45f))

        if (sample.isSettledOpen || fastCommit || settledByStability) {
            lockOverlayOpen(screenHeightPx = bounds.height())
        }
    }

    private fun handleMissingTrackingFrame() {
        consecutiveMissingFrames++
        if (consecutiveMissingFrames >= MAX_MISSING_TRACKING_FRAMES) {
            dismissOverlay()
        }
    }

    private fun beginTrackingOverlay(
        sample: StockDrawerTrackingSample,
        initialOffsetPx: Float,
        nowMs: Long,
    ) {
        ensureOverlayPrewarmed()
        val container = overlayContainer ?: return
        if (!isOverlayAttached) return

        mainHandler.removeCallbacks(finishWarmupRunnable)
        mainHandler.removeCallbacks(syncHomePresenceRunnable)
        mainHandler.removeCallbacks(silentHomeCleanupRunnable)
        mainHandler.removeCallbacks(enableFocusAfterLockRunnable)
        mainHandler.removeCallbacks(verifyFocusLossRunnable)
        settleAnimator?.cancel()
        settleAnimator = null

        overlayState = OverlayState.TRACKING
        isOverlayWarmupComplete = true
        consecutiveMissingFrames = 0
        lastTrackedTopPx = sample.estimatedTopPx
        lastTrackedUptimeMs = nowMs
        stableTopFrameCount = 0
        detachTouchSensor()

        moveLifecycleToResumed()
        externalOffsetYPxState.floatValue = initialOffsetPx
        setOverlayWindowFlags(TRACKING_OVERLAY_FLAGS)
        if (container.visibility != View.VISIBLE) {
            container.visibility = View.VISIBLE
            container.requestApplyInsets()
        }
        container.alpha = 1f
    }

    private fun lockOverlayOpen(screenHeightPx: Int) {
        if (overlayState == OverlayState.OPEN) return
        overlayState = OverlayState.OPEN
        stopFrameLoop()
        detachTouchSensor()

        // Cap the remaining glide distance so fast upward flicks outrun Pixel Launcher's stock
        // drawer cleanly and cover the full screen within ~85ms at 120Hz.
        val maxGlidePx = (screenHeightPx * 0.28f).coerceAtLeast(0f)
        val startOffset = externalOffsetYPxState.floatValue.coerceIn(0f, maxGlidePx)
        externalOffsetYPxState.floatValue = startOffset
        settleAnimator?.cancel()
        if (startOffset > 2f) {
            settleAnimator = ValueAnimator.ofFloat(startOffset, 0f).apply {
                duration = LOCK_OPEN_SETTLE_MS
                interpolator = DecelerateInterpolator()
                addUpdateListener { anim ->
                    externalOffsetYPxState.floatValue = anim.animatedValue as Float
                }
                start()
            }
        } else {
            externalOffsetYPxState.floatValue = 0f
        }

        // Accept touches immediately while briefly deferring window focus until after the silent
        // GLOBAL_ACTION_HOME clears Pixel Launcher's stock drawer underneath our opaque overlay.
        setOverlayWindowFlags(LOCKING_TOUCHABLE_FLAGS)
        overlayContainer?.updateSystemBarAppearance()

        val homeDelayMs = if (startOffset > 2f) LOCK_OPEN_SETTLE_MS else 20L
        mainHandler.removeCallbacks(silentHomeCleanupRunnable)
        mainHandler.postDelayed(silentHomeCleanupRunnable, homeDelayMs)

        mainHandler.removeCallbacks(enableFocusAfterLockRunnable)
        mainHandler.postDelayed(enableFocusAfterLockRunnable, homeDelayMs + FOCUS_ENABLE_AFTER_HOME_MS)
    }

    private fun dismissOverlay(parkGone: Boolean = false) {
        mainHandler.removeCallbacks(syncHomePresenceRunnable)
        mainHandler.removeCallbacks(silentHomeCleanupRunnable)
        mainHandler.removeCallbacks(enableFocusAfterLockRunnable)
        mainHandler.removeCallbacks(verifyFocusLossRunnable)
        settleAnimator?.cancel()
        settleAnimator = null
        stopFrameLoop()

        val wasVisible = overlayState != OverlayState.HIDDEN
        overlayState = OverlayState.HIDDEN
        externalOffsetYPxState.floatValue = 0f
        consecutiveMissingFrames = 0
        lastTrackedTopPx = -1
        lastTrackedUptimeMs = 0L
        stableTopFrameCount = 0

        if (wasVisible) {
            suppressTriggerUntilUptimeMs = SystemClock.uptimeMillis() + POST_DISMISS_SUPPRESS_MS
        }

        overlayViewModel?.apply {
            clearSearch()
            closeFolder()
            dismissDialog()
        }

        overlayContainer?.apply {
            alpha = 0f
            visibility = if (parkGone) View.GONE else View.VISIBLE
        }
        setOverlayWindowFlags(HIDDEN_OVERLAY_FLAGS)
        if (parkGone) {
            moveLifecycleToStopped()
        } else {
            moveLifecycleToStarted()
        }

        val rearmDelay = if (parkGone) SENSOR_REARM_DELAY_MS else HOME_SENSOR_REARM_DELAY_MS
        mainHandler.postDelayed(syncHomePresenceRunnable, rearmDelay)
    }

    private fun openActivityForBackup(action: String) {
        dismissOverlay(parkGone = true)
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_BACKUP_ACTION, action)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        }
        runCatching { startActivity(intent) }
    }

    private fun moveLifecycleToResumed() {
        val owner = overlayLifecycleOwner ?: return
        when (owner.lifecycle.currentState) {
            Lifecycle.State.CREATED -> {
                owner.onStart()
                owner.onResume()
            }

            Lifecycle.State.STARTED -> owner.onResume()
            else -> Unit
        }
    }

    private fun moveLifecycleToStarted() {
        val owner = overlayLifecycleOwner ?: return
        when (owner.lifecycle.currentState) {
            Lifecycle.State.CREATED -> owner.onStart()
            Lifecycle.State.RESUMED -> owner.onPause()
            else -> Unit
        }
    }

    private fun moveLifecycleToStopped() {
        val owner = overlayLifecycleOwner ?: return
        when (owner.lifecycle.currentState) {
            Lifecycle.State.RESUMED -> {
                owner.onPause()
                owner.onStop()
            }

            Lifecycle.State.STARTED -> owner.onStop()
            else -> Unit
        }
    }

    private fun configureLauncherPackageFilter() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val homePackages = runCatching {
            packageManager.queryIntentActivities(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            ).mapNotNull { it.activityInfo?.packageName }
                .filter { (it != packageName) && (it != "android") }
                .toMutableSet()
        }.getOrDefault(mutableSetOf())

        resolveDefaultLauncherPackageCached(force = true)?.let { homePackages.add(it) }

        if (homePackages.isNotEmpty()) {
            val info = serviceInfo
            if (info != null) {
                info.packageNames = homePackages.toTypedArray()
                serviceInfo = info
            }
        }
    }

    private fun resolveDefaultLauncherPackageCached(force: Boolean = false): String? {
        val now = SystemClock.uptimeMillis()
        if (!force && (defaultLauncherPackage != null) &&
            ((now - lastLauncherLookupUptimeMs) < LAUNCHER_CACHE_TTL_MS)
        ) {
            return defaultLauncherPackage
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val resolved = runCatching {
            packageManager.resolveActivity(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )?.activityInfo?.packageName
        }.getOrNull()?.takeIf { (it != packageName) && (it != "android") }

        defaultLauncherPackage = resolved
        lastLauncherLookupUptimeMs = now
        return resolved
    }

    private fun isLauncherWindowActive(): Boolean {
        val launcherPackage = resolveDefaultLauncherPackageCached() ?: return false
        val activeRoot = rootInActiveWindow
        val activePackage = activeRoot?.packageName?.toString()
        if (activePackage != null) {
            return activePackage == launcherPackage
        }
        val allWindows = runCatching { windows }.getOrNull() ?: return false
        val activeApp = allWindows.firstOrNull {
            (it.type == AccessibilityWindowInfo.TYPE_APPLICATION) && it.isActive
        }
        return activeApp?.root?.packageName?.toString() == launcherPackage
    }

    private fun isRecentsActiveNow(launcherPackage: String): Boolean {
        val root = findLauncherRootNode(launcherPackage) ?: return false
        val bounds = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
        val recentsNodes = runCatching {
            root.findAccessibilityNodeInfosByViewId("$launcherPackage:id/overview_panel")
        }.getOrNull().orEmpty()
        if (recentsNodes.isEmpty()) return false
        val rect = Rect()
        return recentsNodes.any { node ->
            if (!node.isVisibleToUser) return@any false
            node.getBoundsInScreen(rect)
            val w = (rect.right.coerceIn(0, bounds.width()) - rect.left.coerceIn(0, bounds.width()))
                .coerceAtLeast(0)
            val h = (rect.bottom.coerceIn(0, bounds.height()) - rect.top.coerceIn(0, bounds.height()))
                .coerceAtLeast(0)
            (w >= (bounds.width() * 0.35f)) && (h >= (bounds.height() * 0.20f))
        }
    }

    private fun findLauncherRootNode(launcherPackage: String): AccessibilityNodeInfo? {
        val activeRoot = rootInActiveWindow
        if (activeRoot?.packageName?.toString() == launcherPackage) {
            return activeRoot
        }
        val allWindows = runCatching { windows }.getOrNull() ?: return null
        for (window in allWindows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = window.root ?: continue
            if (root.packageName?.toString() == launcherPackage) {
                return root
            }
        }
        return null
    }

    private fun queryTrackingSnapshots(
        root: AccessibilityNodeInfo,
        launcherPackage: String,
    ): List<AccessibilityNodeSnapshot> {
        val fastResult = ArrayList<AccessibilityNodeSnapshot>(6)
        val rect = Rect()

        fun appendMatches(entryId: String) {
            val matches = runCatching {
                root.findAccessibilityNodeInfosByViewId("$launcherPackage:id/$entryId")
            }.getOrNull() ?: return
            for (node in matches) {
                node.getBoundsInScreen(rect)
                fastResult.add(
                    AccessibilityNodeSnapshot(
                        viewIdResourceName = node.viewIdResourceName,
                        className = node.className?.toString(),
                        isVisibleToUser = node.isVisibleToUser,
                        isFocused = node.isFocused,
                        left = rect.left,
                        top = rect.top,
                        right = rect.right,
                        bottom = rect.bottom,
                    ),
                )
            }
        }

        for (entryId in StockDrawerTracker.PIXEL_PRIMARY_QUERY_IDS) {
            appendMatches(entryId)
            if ((entryId == "overview_panel") && fastResult.any { it.isVisibleToUser }) {
                return fastResult
            }
        }
        if (fastResult.isNotEmpty()) {
            return fastResult
        }
        for (entryId in StockDrawerTracker.PIXEL_FALLBACK_QUERY_IDS) {
            appendMatches(entryId)
        }
        if (fastResult.isNotEmpty()) {
            return fastResult
        }
        return collectNodeSnapshots(root)
    }

    private fun collectNodeSnapshots(root: AccessibilityNodeInfo): List<AccessibilityNodeSnapshot> {
        val result = ArrayList<AccessibilityNodeSnapshot>(48)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        val rect = Rect()
        stack.addLast(root)

        while (stack.isNotEmpty() && (result.size < MAX_INSPECTED_NODES)) {
            val node = stack.removeLast()
            node.getBoundsInScreen(rect)
            result.add(
                AccessibilityNodeSnapshot(
                    viewIdResourceName = node.viewIdResourceName,
                    className = node.className?.toString(),
                    isVisibleToUser = node.isVisibleToUser,
                    isFocused = node.isFocused,
                    left = rect.left,
                    top = rect.top,
                    right = rect.right,
                    bottom = rect.bottom,
                ),
            )
            val childCount = node.childCount
            for (i in (childCount - 1) downTo 0) {
                val child = node.getChild(i) ?: continue
                stack.addLast(child)
            }
        }
        return result
    }

    companion object {
        private const val HIDDEN_OVERLAY_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS

        private const val TRACKING_OVERLAY_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS

        private const val LOCKING_TOUCHABLE_FLAGS =
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS

        private const val OPEN_INTERACTIVE_FLAGS =
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS

        private const val MAX_INSPECTED_NODES = 180
        private const val LAUNCHER_CACHE_TTL_MS = 10_000L
        private const val WARMUP_DURATION_MS = 280L
        private const val TOUCH_WATCH_WINDOW_MS = 1_100L
        private const val EVENT_WATCH_WINDOW_MS = 650L
        private const val LOCK_OPEN_SETTLE_MS = 85L
        private const val FOCUS_ENABLE_AFTER_HOME_MS = 65L
        private const val POST_HOME_SUPPRESS_MS = 750L
        private const val POST_HOME_WINDOW_LOSS_GRACE_MS = 550L
        private const val POST_DISMISS_SUPPRESS_MS = 120L
        private const val FOCUS_LOSS_VERIFY_DELAY_MS = 120L
        private const val HOME_SENSOR_REARM_DELAY_MS = 40L
        private const val SENSOR_REARM_DELAY_MS = 150L
        private const val POST_TAP_HOME_RECHECK_MS = 450L
        private const val TOP_COVER_LEAD_DP = 56f
        private const val MAX_MISSING_TRACKING_FRAMES = 3
        private const val SETTLE_JITTER_PX = 4
        private const val STABLE_FRAMES_TO_LOCK = 4
    }
}

private class OverlayLifecycleOwner :
    LifecycleOwner,
    SavedStateRegistryOwner,
    ViewModelStoreOwner,
    OnBackPressedDispatcherOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()
    override val onBackPressedDispatcher = OnBackPressedDispatcher()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    fun onCreate() {
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onStart() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }

    fun onResume() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onPause() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    }

    fun onStop() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }

    fun onDestroy() {
        if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        store.clear()
    }
}

@SuppressLint("ViewConstructor")
private class OverlayContainerLayout(
    context: Context,
    private val onBackKey: () -> Unit,
    private val onFocusChanged: (Boolean) -> Unit,
) : FrameLayout(context) {

    private val backInvokedCallback = OnBackInvokedCallback { onBackKey() }
    private var registeredBackDispatcher: OnBackInvokedDispatcher? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val dispatcher = findOnBackInvokedDispatcher()
        if (dispatcher != null) {
            runCatching {
                dispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    backInvokedCallback,
                )
                registeredBackDispatcher = dispatcher
            }
        }
        updateSystemBarAppearance()
        requestApplyInsets()
    }

    override fun onDetachedFromWindow() {
        registeredBackDispatcher?.let { dispatcher ->
            runCatching { dispatcher.unregisterOnBackInvokedCallback(backInvokedCallback) }
        }
        registeredBackDispatcher = null
        super.onDetachedFromWindow()
    }

    override fun dispatchApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val wm = context.getSystemService(WindowManager::class.java)
        val metricInsets = wm.currentWindowMetrics.windowInsets

        val statusFromEvent = insets.getInsets(WindowInsets.Type.statusBars())
        val statusFromMetrics = metricInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars())
        val cutoutFromEvent = insets.getInsets(WindowInsets.Type.displayCutout())
        val cutoutFromMetrics = metricInsets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout())

        val resolvedTop = maxOf(
            statusFromEvent.top,
            statusFromMetrics.top,
            cutoutFromEvent.top,
            cutoutFromMetrics.top,
        )
        val resolvedStatus = Insets.of(
            maxOf(statusFromEvent.left, statusFromMetrics.left),
            resolvedTop,
            maxOf(statusFromEvent.right, statusFromMetrics.right),
            maxOf(statusFromEvent.bottom, statusFromMetrics.bottom),
        )

        val navFromEvent = insets.getInsets(WindowInsets.Type.navigationBars())
        val navFromMetrics = metricInsets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
        val resolvedNav = Insets.of(
            maxOf(navFromEvent.left, navFromMetrics.left),
            maxOf(navFromEvent.top, navFromMetrics.top),
            maxOf(navFromEvent.right, navFromMetrics.right),
            maxOf(navFromEvent.bottom, navFromMetrics.bottom),
        )

        val patched = WindowInsets.Builder(insets)
            .setInsets(WindowInsets.Type.statusBars(), resolvedStatus)
            .setInsetsIgnoringVisibility(WindowInsets.Type.statusBars(), resolvedStatus)
            .setVisible(WindowInsets.Type.statusBars(), true)
            .setInsets(WindowInsets.Type.navigationBars(), resolvedNav)
            .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), resolvedNav)
            .setVisible(WindowInsets.Type.navigationBars(), true)
            .build()

        return super.dispatchApplyWindowInsets(patched)
    }

    fun updateSystemBarAppearance() {
        val controller = windowInsetsController ?: return
        val nightMode =
            resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isDarkTheme = nightMode == Configuration.UI_MODE_NIGHT_YES
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
            WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        val appearance = if (isDarkTheme) 0 else mask
        controller.setSystemBarsAppearance(appearance, mask)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        onFocusChanged(hasWindowFocus)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if ((event.keyCode == KeyEvent.KEYCODE_BACK) &&
            (event.action == KeyEvent.ACTION_UP) &&
            !event.isCanceled
        ) {
            onBackKey()
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@SuppressLint("ViewConstructor")
private class HomeTouchSensorView(
    context: Context,
    private val onOutsideTouchDown: () -> Unit,
) : View(context) {

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouchDown()
        }
        return false
    }
}
