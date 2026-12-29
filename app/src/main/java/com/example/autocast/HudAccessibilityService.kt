package com.example.autocast

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.hudcenter.app.BootGuard
import com.hudcenter.app.Coordinator
import com.hudswitch.test.VietmapMirror
import com.hudswitch.test.HudWindows
import com.hudswitch.test.Hud

/**
 * Dich vu Tro nang duy nhat cua app: thao tac tren trang Cast / Bluetooth trong mot phien ket noi,
 * va cho phan Hien thi muon quyen chup man hinh de chieu cua so noi VietMap ([VietmapMirror]).
 */
class HudAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var scanScheduled = false
    private var timeoutMessageShown = false
    private var selectedMessageShown = false
    private var currentHudSessionStartedAt = 0L
    private var currentBluetoothSessionStartedAt = 0L
    private var bluetoothStateQueryInFlight = false
    private var lastBluetoothState: BluetoothHelper.A2dpState? = null

    // Chi dung cho ban chan doan: ghi lai luc gio he thong bi chinh.
    private var clockReceiver: BroadcastReceiver? = null
    private var hudWindows: HudWindows? = null
    private var mirror: VietmapMirror? = null

    private val scanRunnable = object : Runnable {
        override fun run() {
            scanScheduled = false
            scanActiveWindow()
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        mirror?.close()
        mirror = VietmapMirror(this)
        hudWindows?.close()
        hudWindows = HudWindows(this)
        if (BuildConfig.DIAGNOSTIC) {
            DiagnosticRecorder.snapshot(this, "service_connected")
            if (clockReceiver == null) {
                clockReceiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        DiagnosticRecorder.checkClock(context, "time_changed")
                    }
                }.also {
                    ContextCompat.registerReceiver(
                        this,
                        it,
                        IntentFilter(Intent.ACTION_TIME_CHANGED),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                }
            }
        }
        scheduleScan(200L)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.let { mirror?.onEvent(it); hudWindows?.event(it) }
        val hudRelevant = AutoConnectSession.isActive(this) || AutoConnectSession.hasExpired(this)
        val bluetoothRelevant = BluetoothSyncSession.isActive(this) || BluetoothSyncSession.hasExpired(this)
        if (!hudRelevant && !bluetoothRelevant) return

        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            DiagnosticLog.log(
                this,
                "A11Y_WINDOW package=${event.packageName?.toString().orEmpty()} " +
                    "class=${event.className?.toString().orEmpty()} " +
                    "hudActive=${AutoConnectSession.isActive(this)} btActive=${BluetoothSyncSession.isActive(this)}"
            )
        }

        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> scheduleScan(180L)
            else -> Unit
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacksAndMessages(null)
        scanScheduled = false
        bluetoothStateQueryInFlight = false
        // Khong de phien dang chay bi treo sau khi bi ngat ngang.
        scheduleScan(RETRY_INTERVAL_MS)
    }

    override fun onDestroy() {
        clockReceiver?.let { unregisterReceiver(it) }
        clockReceiver = null
        mirror?.close()
        hudWindows?.close()
        hudWindows = null
        mirror = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun scheduleScan(delayMs: Long) {
        if (scanScheduled) return
        scanScheduled = true
        handler.postDelayed(scanRunnable, delayMs)
    }

    private fun scanActiveWindow() {
        resetSessionFlagsIfNeeded()

        if (BuildConfig.DIAGNOSTIC) {
            if (BluetoothSyncSession.isActive(this)) {
                DiagnosticRecorder.window(this, rootInActiveWindow, BluetoothSyncSession.startedAt(this))
            } else if (AutoConnectSession.isActive(this)) {
                DiagnosticRecorder.window(this, rootInActiveWindow, AutoConnectSession.startedAt(this))
            }
        }

        if (BluetoothSyncSession.hasExpired(this)) {
            handleBluetoothTimeout()
            return
        }

        if (BluetoothSyncSession.isActive(this)) {
            scanBluetooth(rootInActiveWindow)
            return
        }

        if (AutoConnectSession.hasExpired(this)) {
            val mode = AutoConnectSession.mode(this)
            val silent = AutoConnectSession.isSilent(this)
            val preferredTarget = AutoConnectSession.preferredTarget(this)
                .ifBlank { AppPreferences.getPreferredHudName(this) }
            DiagnosticLog.log(this, "HUD_TIMEOUT mode=$mode target=$preferredTarget")
            DiagnosticRecorder.snapshot(this, "hud_timeout")
            Coordinator.note(this, "Hết giờ: không nối/ngắt được HUD")
            Coordinator.onConnectionFinished(this, false)
            AutoConnectSession.clear(this)
            showTimeoutMessageOnce(mode, silent, preferredTarget)
            // Khong day nguoi dung ve Home neu ho da chuyen sang app khac.
            if (silent && SettingsPackages.owns(this, rootInActiveWindow)) {
                closeAllVisibleScreens()
            }
            return
        }

        if (!AutoConnectSession.isActive(this)) return

        val root = rootInActiveWindow
        when (AutoConnectSession.mode(this)) {
            AutoConnectSession.Mode.CONNECT -> scanConnect(root)
            AutoConnectSession.Mode.DISCONNECT -> scanDisconnect(root)
        }
    }

    private fun resetSessionFlagsIfNeeded() {
        val hudStartedAt = AutoConnectSession.startedAt(this)
        if (hudStartedAt > 0L && hudStartedAt != currentHudSessionStartedAt) {
            currentHudSessionStartedAt = hudStartedAt
            timeoutMessageShown = false
            selectedMessageShown = false
        }

        val bluetoothStartedAt = BluetoothSyncSession.startedAt(this)
        if (bluetoothStartedAt > 0L && bluetoothStartedAt != currentBluetoothSessionStartedAt) {
            currentBluetoothSessionStartedAt = bluetoothStartedAt
            bluetoothStateQueryInFlight = false
            lastBluetoothState = null
            DiagnosticLog.log(
                this,
                "BT_SESSION_OBSERVED mode=${BluetoothSyncSession.mode(this)} target=${BluetoothSyncSession.target(this)}"
            )
        }
    }

    // ---------------------------------------------------------------------
    // HUD / CAST
    // ---------------------------------------------------------------------

    private fun scanConnect(root: AccessibilityNodeInfo?) {
        val preferred = AutoConnectSession.preferredTarget(this)
            .ifBlank { AppPreferences.getPreferredHudName(this) }
        val fallback = AutoConnectSession.fallbackTarget(this)
        val chosen = AutoConnectSession.chosenTarget(this).ifBlank { preferred }
        val targetClicked = AutoConnectSession.wasTargetClicked(this)

        val detectedState = ConnectionStateDetector.detect(this)
        DiagnosticRecorder.state(this, "connect", detectedState)
        if (detectedState.connected &&
            (targetClicked || AutoConnectSession.elapsedMs(this) > MIN_STATE_CHECK_DELAY_MS)
        ) {
            completeHudConnect(detectedState.displayName ?: chosen)
            return
        }

        if (root == null || !SettingsPackages.owns(this, root)) {
            maybeRelaunchCast(MAX_CAST_LAUNCHES_OUTSIDE_SETTINGS)
            scheduleScan(RETRY_INTERVAL_MS)
            return
        }

        if (targetClicked) {
            val clickAge = SessionClock.now() - AutoConnectSession.targetClickedAt(this)
            when (rowStatus(root, chosen)) {
                // Android chua kip bao qua MediaRouter; chi tin giao dien neu keo dai.
                LinkStatus.CONNECTED -> if (clickAge >= UI_ONLY_CONNECTED_MS) {
                    completeHudConnect(chosen)
                    return
                }

                LinkStatus.IN_PROGRESS -> Unit

                else -> {
                    if (maybeClickHudConfirmation(root, HUD_CONNECT_CONFIRMATION_LABELS)) return
                    if (clickAge >= HUD_CONNECT_RETRY_MS) {
                        DiagnosticLog.log(this, "HUD_CONNECT_RETRY target=$chosen age=$clickAge")
                        AutoConnectSession.resetTargetClick(this)
                    }
                }
            }
            scheduleScan(RETRY_INTERVAL_MS)
            return
        }

        if (AutoConnectSession.clickCount(this) < MAX_HUD_CLICKS && !isBluetoothPage(root)) {
            val mayUseFallback = fallback.isNotBlank() &&
                AutoConnectSession.elapsedMs(this) >= AutoConnectSession.PREFERRED_SEARCH_GRACE_MS
            for (name in listOfNotNull(preferred, fallback.takeIf { mayUseFallback })) {
                val node = findTargetNode(root, name) ?: continue
                when (rowStatus(root, name)) {
                    // HUD dang tu noi: bam vao se mo hop thoai ngat ket noi.
                    LinkStatus.IN_PROGRESS, LinkStatus.CONNECTED -> {
                        scheduleScan(RETRY_INTERVAL_MS)
                        return
                    }

                    else -> if (clickNodeOrClickableParent(node)) {
                        markSelected(name, root)
                        return
                    }
                }
            }
        }

        if (maybeGoToCastPage(root)) return
        scheduleScan(RETRY_INTERVAL_MS)
    }

    private fun markSelected(targetName: String, root: AccessibilityNodeInfo) {
        AutoConnectSession.markTargetClicked(
            context = this,
            targetName = targetName,
            packageName = root.packageName?.toString()
        )
        if (!AutoConnectSession.isSilent(this)) {
            showSelectedMessageOnce(targetName)
        }
        scheduleScan(900L)
    }

    private fun scanDisconnect(root: AccessibilityNodeInfo?) {
        val targets = hudDisconnectTargetCandidates()
        val hudName = targets.firstOrNull().orEmpty()
        val targetClicked = AutoConnectSession.wasTargetClicked(this)
        val confirmationClicked = AutoConnectSession.wasConfirmationClicked(this)

        // Chi ket luan "da ngat" khi Android bao khong con HUD. Roi khoi trang
        // Settings hay khong thay ten HUD deu khong phai la bang chung.
        val state = ConnectionStateDetector.detect(this)
        DiagnosticRecorder.state(this, "disconnect", state)
        if (!state.connected &&
            state.source == ConnectionStateDetector.Source.MEDIA_ROUTER &&
            (confirmationClicked || AutoConnectSession.elapsedMs(this) > MIN_STATE_CHECK_DELAY_MS)
        ) {
            completeHudDisconnect(hudName)
            return
        }

        if (root == null || !SettingsPackages.owns(this, root)) {
            maybeRelaunchCast(MAX_CAST_LAUNCHES_OUTSIDE_SETTINGS)
            scheduleScan(RETRY_INTERVAL_MS)
            return
        }

        if (confirmationClicked) {
            val age = SessionClock.now() - AutoConnectSession.confirmationClickedAt(this)
            if (age >= HUD_DISCONNECT_RETRY_MS) {
                DiagnosticLog.log(this, "HUD_DISCONNECT_RETRY reason=still_connected age=$age")
                AutoConnectSession.resetTargetClick(this)
            }
            scheduleScan(RETRY_INTERVAL_MS)
            return
        }

        if (!isBluetoothPage(root)) {
            val targetName = targets.firstOrNull { findTargetNode(root, it) != null }

            // Hop thoai cua HUD co ten HUD va nut Disconnect.
            if (targetName != null || targetClicked) {
                val button = findFirstExactNode(root, HUD_DISCONNECT_LABELS)
                if (button != null && clickNodeOrClickableParent(button)) {
                    AutoConnectSession.markConfirmationClicked(this)
                    DiagnosticLog.log(this, "HUD_DISCONNECT_CLICK target=${targetName ?: hudName}")
                    scheduleScan(900L)
                    return
                }
            }

            if (targetClicked) {
                val clickAge = SessionClock.now() - AutoConnectSession.targetClickedAt(this)
                if (clickAge >= HUD_DISCONNECT_RETRY_MS) {
                    DiagnosticLog.log(this, "HUD_DISCONNECT_RETRY reason=no_dialog age=$clickAge")
                    AutoConnectSession.resetTargetClick(this)
                }
                scheduleScan(RETRY_INTERVAL_MS)
                return
            }

            if (AutoConnectSession.clickCount(this) < MAX_HUD_CLICKS) {
                // Dong "Connected" khong co ten HUD chi hop le ngay trong trang Cast.
                val node = targetName?.let { findTargetNode(root, it) }
                    ?: if (isCastPage(root)) findConnectedStatusNode(root) else null
                if (node != null && clickNodeOrClickableParent(node)) {
                    val packageName = root.packageName?.toString()
                    AutoConnectSession.markTargetClicked(this, targetName.orEmpty(), packageName)
                    DiagnosticLog.log(
                        this,
                        "HUD_TARGET_CLICK target=${targetName.orEmpty()} package=$packageName"
                    )
                    scheduleScan(800L)
                    return
                }
            }
        }

        if (maybeGoToCastPage(root)) return
        scheduleScan(RETRY_INTERVAL_MS)
    }

    private fun hudDisconnectTargetCandidates(): List<String> =
        listOf(
            AutoConnectSession.preferredTarget(this),
            AppPreferences.getLastConnectedHudName(this),
            AppPreferences.getPreferredHudName(this)
        ).map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy(::normalizeDeviceName)

    /** Dua giao dien ve trang Cast. Tra ve true neu da thao tac va da hen lan quet sau. */
    private fun maybeGoToCastPage(root: AccessibilityNodeInfo): Boolean {
        if (isCastPage(root)) {
            if (!maybeScrollForHudTarget(root)) return false
            scheduleScan(550L)
            return true
        }

        if (!AutoConnectSession.wasCastEntryClicked(this)) {
            val entry = findLabelNodes(root, HUD_CAST_ENTRY_LABELS).firstOrNull { rowOf(it) != null }
            if (entry != null && clickNodeOrClickableParent(entry)) {
                AutoConnectSession.markCastEntryClicked(this)
                scheduleScan(650L)
                return true
            }
        }

        if (!AutoConnectSession.wasConnectionPrefsClicked(this)) {
            val preferences = findFirstNodeContainingAny(root, CONNECTION_PREFERENCES_LABELS)
            if (preferences != null && clickNodeOrClickableParent(preferences)) {
                AutoConnectSession.markConnectionPrefsClicked(this)
                scheduleScan(650L)
                return true
            }
        }

        // Trang la (hang dat ten khac) thi cho lau hon truoc khi mo lai.
        val strangePageTooLong = SessionClock.now() - AutoConnectSession.lastCastLaunchAt(this) >=
            STRANGE_PAGE_RELAUNCH_MS
        if ((isBluetoothPage(root) || strangePageTooLong) && maybeRelaunchCast(MAX_CAST_LAUNCHES)) {
            scheduleScan(650L)
            return true
        }
        if (maybeScrollForHudTarget(root)) {
            scheduleScan(550L)
            return true
        }
        return false
    }

    private fun maybeRelaunchCast(maxLaunches: Int): Boolean {
        val sinceLast = SessionClock.now() - AutoConnectSession.lastCastLaunchAt(this)
        if (AutoConnectSession.castLaunchCount(this) >= maxLaunches ||
            sinceLast < CAST_RELAUNCH_INTERVAL_MS
        ) {
            return false
        }
        val opened = CastSettingsLauncher.open(this, silent = true)
        AutoConnectSession.markCastRelaunched(this)
        DiagnosticLog.log(this, "CAST_RELAUNCH opened=$opened")
        return opened
    }

    /** Trang Cast co chu "Cast" lam tieu de; trang khac co the co DONG "Cast" bam duoc. */
    private fun isCastPage(root: AccessibilityNodeInfo): Boolean =
        findLabelNodes(root, HUD_CAST_ENTRY_LABELS).any { rowOf(it) == null }

    private fun isBluetoothPage(root: AccessibilityNodeInfo): Boolean =
        findLabelNodes(root, BLUETOOTH_PAGE_TITLES).any { rowOf(it) == null }

    private fun findLabelNodes(
        root: AccessibilityNodeInfo,
        labels: List<String>
    ): List<AccessibilityNodeInfo> = allNodes(root).filter { node ->
        labels.any { label ->
            node.text?.toString()?.trim().equals(label, ignoreCase = true) ||
                node.contentDescription?.toString()?.trim().equals(label, ignoreCase = true)
        }
    }

    private fun allNodes(root: AccessibilityNodeInfo): List<AccessibilityNodeInfo> {
        val result = ArrayList<AccessibilityNodeInfo>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty() && result.size < MAX_TEXT_NODES) {
            val node = queue.removeFirst()
            result.add(node)
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(queue::add)
            }
        }
        return result
    }

    /** Dong danh sach (vung bam duoc) chua node; null neu node nam ngoai danh sach. */
    private fun rowOf(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var level = 0
        while (current != null && level <= MAX_ROW_PARENT_LEVELS) {
            if (current.isClickable) return current
            current = current.parent
            level++
        }
        return null
    }

    /** Trang thai cua dung thiet bi, chi doc chu trong dong cua thiet bi do. */
    private fun rowStatus(root: AccessibilityNodeInfo, targetName: String): LinkStatus {
        val row = findTargetNode(root, targetName)?.let(::rowOf) ?: return LinkStatus.UNKNOWN
        val target = normalizeDeviceName(targetName)
        return LinkStatus.ofTexts(
            collectTexts(row).filterNot { normalizeDeviceName(it).contains(target) }
        )
    }

    private fun findFirstNodeContainingAny(
        root: AccessibilityNodeInfo,
        labels: List<String>
    ): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0
        while (queue.isNotEmpty() && inspected < MAX_TEXT_NODES) {
            val node = queue.removeFirst()
            inspected++
            val values = sequenceOf(node.text, node.contentDescription)
                .filterNotNull()
                .map { it.toString().trim() }
                .filter { it.isNotEmpty() }
                .toList()
            val matches = values.any { value ->
                labels.any { label ->
                    value.equals(label, ignoreCase = true) ||
                        value.contains(label, ignoreCase = true)
                }
            }
            if (matches) return node

            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(queue::add)
            }
        }
        return null
    }

    private fun maybeScrollForHudTarget(root: AccessibilityNodeInfo): Boolean {
        if (AutoConnectSession.scrollCount(this) >= MAX_HUD_SCROLLS) return false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0
        while (queue.isNotEmpty() && inspected < MAX_TEXT_NODES) {
            val node = queue.removeFirst()
            inspected++
            if (node.isScrollable && node.isEnabled) {
                val scrolled = node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                if (scrolled) {
                    AutoConnectSession.incrementScrollCount(this)
                    return true
                }
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(queue::add)
            }
        }
        return false
    }

    private fun maybeClickHudConfirmation(
        root: AccessibilityNodeInfo,
        labels: List<String>
    ): Boolean {
        if (!AutoConnectSession.isWithinConfirmationWindow(this)) return false
        if (AutoConnectSession.wasConfirmationClicked(this)) return false

        val node = findFirstExactNode(root, labels) ?: return false
        if (clickNodeOrClickableParent(node)) {
            AutoConnectSession.markConfirmationClicked(this)
            scheduleScan(900L)
            return true
        }
        return false
    }

    private fun completeHudConnect(targetName: String) {
        DiagnosticLog.log(this, "HUD_CONNECT_COMPLETE target=$targetName")
        BootGuard.mark(this, "HUD vừa nối xong, chuyển sang Bluetooth")
        Coordinator.note(this, "HUD đã nối: $targetName")
        DiagnosticRecorder.snapshot(this, "hud_connected")
        val silent = AutoConnectSession.isSilent(this)
        AutoConnectSession.clear(this)
        AppPreferences.updateKnownConnectionState(this, true, targetName)

        if (!silent) {
            Toast.makeText(
                this,
                getString(R.string.hud_connected, targetName),
                Toast.LENGTH_LONG
            ).show()
        }

        if (BluetoothSyncManager.startForHudState(this, true, targetName)) {
            scheduleScan(300L)
            return
        }

        finishWholeOperation(true)
    }

    private fun completeHudDisconnect(targetName: String) {
        DiagnosticLog.log(this, "HUD_DISCONNECT_CONFIRMED target=$targetName")
        DiagnosticRecorder.snapshot(this, "hud_disconnected")
        AutoConnectSession.clear(this)
        AppPreferences.updateKnownConnectionState(this, false, null)
        Toast.makeText(
            this,
            getString(
                R.string.hud_disconnected,
                targetName.ifBlank { getString(R.string.hud_generic_name) }
            ),
            Toast.LENGTH_LONG
        ).show()

        val bluetoothStarted = BluetoothSyncManager.startForHudState(this, false, targetName)
        DiagnosticLog.log(this, "HUD_DISCONNECT_BT_HANDOFF started=$bluetoothStarted")
        if (bluetoothStarted) {
            scheduleScan(300L)
            return
        }

        finishWholeOperation(false)
    }

    // ---------------------------------------------------------------------
    // BLUETOOTH A2DP SYNC
    // ---------------------------------------------------------------------

    private fun scanBluetooth(root: AccessibilityNodeInfo?) {
        val target = BluetoothSyncSession.target(this)
            .ifBlank { AppPreferences.getBluetoothDeviceName(this) }
        val mode = BluetoothSyncSession.mode(this)

        // V2.7.4: sau khi HUD ngat, firmware co the tu dong nem Settings ve Home.
        // Bat buoc dam bao man hinh Bluetooth thuc su dang o foreground. Neu
        // khong, mo lai Bluetooth Settings theo nhip retry. Khong duoc dung A2DP
        // API de ket thuc truoc khi UI Bluetooth tung duoc nhin thay.
        if (!ensureBluetoothUiVisible(root, target)) {
            scheduleScan(BLUETOOTH_UI_RETRY_MS)
            return
        }

        if (lastBluetoothState == null) {
            // Dang cho ket qua truy van; callback se hen lan quet tiep theo.
            if (bluetoothStateQueryInFlight) return
            bluetoothStateQueryInFlight = true
            val startedAt = BluetoothSyncSession.startedAt(this)
            BluetoothHelper.queryA2dpState(this, target) { state ->
                bluetoothStateQueryInFlight = false
                if (BluetoothSyncSession.isActive(this) &&
                    BluetoothSyncSession.startedAt(this) == startedAt
                ) {
                    lastBluetoothState = state
                }
                scheduleScan(80L)
            }
            return
        }

        val state = lastBluetoothState
        val targetVisible = root != null && findTargetNode(root, target) != null
        val uiStatus = root?.let { bluetoothUiStatus(it, target) } ?: LinkStatus.UNKNOWN
        val systemSaysConnected = state == BluetoothHelper.A2dpState.CONNECTED ||
            BluetoothHelper.isTargetBluetoothAudioOutputConnected(this, target)

        // Thiet bi dang tu noi/ngat: cho xong, khong bam chen vao.
        if (uiStatus == LinkStatus.IN_PROGRESS) {
            requestFreshBluetoothState(BLUETOOTH_RETRY_MS)
            return
        }

        val elapsed = BluetoothSyncSession.elapsedMs(this)
        when (mode) {
            BluetoothSyncSession.Mode.CONNECT -> {
                val clickedLongEnough = BluetoothSyncSession.wasTargetClicked(this) &&
                    SessionClock.now() - BluetoothSyncSession.targetClickedAt(this) >=
                    BLUETOOTH_CONNECT_SETTLE_MS
                if (uiStatus == LinkStatus.CONNECTED ||
                    (!targetVisible && clickedLongEnough && systemSaysConnected)
                ) {
                    DiagnosticLog.log(
                        this,
                        "BT_CONNECT_COMPLETE target=$target ui=$uiStatus system=$systemSaysConnected"
                    )
                    completeBluetoothSync()
                    return
                }
            }

            BluetoothSyncSession.Mode.DISCONNECT -> {
                val confirmed = BluetoothSyncSession.wasConfirmationClicked(this) &&
                    SessionClock.now() - BluetoothSyncSession.confirmationClickedAt(this) >=
                    BLUETOOTH_DISCONNECT_SETTLE_MS
                // Da ngat san tu truoc: khong bam vao dong thiet bi vi se noi lai.
                val alreadyDisconnected = state == BluetoothHelper.A2dpState.DISCONNECTED &&
                    elapsed >= if (targetVisible) {
                        BLUETOOTH_ALREADY_OFF_VISIBLE_MS
                    } else {
                        BLUETOOTH_ALREADY_OFF_HIDDEN_MS
                    }
                if (uiStatus != LinkStatus.CONNECTED && !systemSaysConnected &&
                    (confirmed || alreadyDisconnected)
                ) {
                    DiagnosticLog.log(
                        this,
                        "BT_DISCONNECT_COMPLETE target=$target ui=$uiStatus clicked=$confirmed"
                    )
                    completeBluetoothSync()
                    return
                }
            }
        }

        if (root == null) {
            lastBluetoothState = null
            scheduleScan(BLUETOOTH_RETRY_MS)
            return
        }

        when (mode) {
            BluetoothSyncSession.Mode.CONNECT -> scanBluetoothConnect(root, target)
            BluetoothSyncSession.Mode.DISCONNECT -> scanBluetoothDisconnect(root, target)
        }
    }

    private fun ensureBluetoothUiVisible(
        root: AccessibilityNodeInfo?,
        target: String
    ): Boolean {
        if (root != null && isBluetoothUiContext(root, target)) {
            return true
        }

        val elapsed = BluetoothSyncSession.elapsedMs(this)
        val lastLaunch = BluetoothSyncSession.lastSettingsLaunchAt(this)
        val sinceLastLaunch = if (lastLaunch > 0L) {
            SessionClock.now() - lastLaunch
        } else {
            Long.MAX_VALUE
        }

        // Cho lan launch dau tien do BluetoothSyncManager hen gio duoc thuc hien.
        // Sau do neu firmware tra ve Home, AccessibilityService se mo lai toi da
        // vai lan, nen thao tac khong bi roi sau buoc ngat HUD.
        val canRelaunch = elapsed >= BLUETOOTH_UI_INITIAL_GRACE_MS &&
            sinceLastLaunch >= BLUETOOTH_UI_RELAUNCH_INTERVAL_MS &&
            BluetoothSyncSession.settingsLaunchCount(this) < MAX_BLUETOOTH_SETTINGS_LAUNCHES

        if (canRelaunch && BluetoothSettingsLauncher.open(this)) {
            BluetoothSyncSession.markSettingsLaunched(this)
        }
        return false
    }

    private fun isBluetoothUiContext(
        root: AccessibilityNodeInfo,
        target: String
    ): Boolean {
        if (!SettingsPackages.owns(this, root)) return false
        return isBluetoothPage(root) || findTargetNode(root, target) != null
    }

    private fun bluetoothUiStatus(root: AccessibilityNodeInfo, target: String): LinkStatus {
        val inRow = rowStatus(root, target)
        if (inRow != LinkStatus.UNKNOWN) return inRow

        // Trang chi tiet: ten thiet bi la tieu de, khong nam trong dong nao.
        val title = findTargetNode(root, target) ?: return LinkStatus.UNKNOWN
        if (rowOf(title) != null) return LinkStatus.UNKNOWN
        val summary = allNodes(root)
            .firstOrNull { it.viewIdResourceName.orEmpty().endsWith("entity_header_summary") }
            ?.text?.toString().orEmpty()
        val status = LinkStatus.parse(summary)
        if (status != LinkStatus.UNKNOWN) return status
        return when {
            findFirstExactNode(root, BLUETOOTH_DISCONNECT_LABELS)?.isEnabled == true ->
                LinkStatus.CONNECTED
            findFirstExactNode(root, BLUETOOTH_CONNECT_LABELS)?.isEnabled == true ->
                LinkStatus.DISCONNECTED
            else -> LinkStatus.UNKNOWN
        }
    }

    private fun scanBluetoothConnect(root: AccessibilityNodeInfo, target: String) {
        val targetNode = findTargetNode(root, target)
        if (targetNode == null) {
            maybeRevealBluetoothTarget(root)
            return
        }

        if (!BluetoothSyncSession.wasTargetClicked(this)) {
            if (BluetoothSyncSession.clickCount(this) < MAX_BLUETOOTH_CLICKS &&
                clickNodeOrClickableParent(targetNode)
            ) {
                DiagnosticLog.log(this, "BT_CONNECT_CLICK_ROW target=$target")
                BluetoothSyncSession.markTargetClicked(this)
                requestFreshBluetoothState(1_000L)
                return
            }
        }

        // Chi bam Connect/OK khi cua so khong phai danh sach nhieu thiet bi.
        if (rowOf(targetNode) == null && !BluetoothSyncSession.wasConfirmationClicked(this)) {
            val connectButton = findFirstExactNode(root, BLUETOOTH_CONNECT_LABELS)
            if ((connectButton != null && clickNodeOrClickableParent(connectButton)) ||
                maybeClickBluetoothGenericConfirmation(root, target, BLUETOOTH_CONNECT_CUES)
            ) {
                BluetoothSyncSession.markConfirmationClicked(this)
                requestFreshBluetoothState(1_100L)
                return
            }
        }

        if (BluetoothSyncSession.wasTargetClicked(this) &&
            SessionClock.now() - BluetoothSyncSession.targetClickedAt(this) >=
            BLUETOOTH_CONNECT_RETRY_MS
        ) {
            DiagnosticLog.log(this, "BT_CONNECT_RETRY target=$target")
            BluetoothSyncSession.resetTargetClick(this)
        }
        requestFreshBluetoothState(BLUETOOTH_RETRY_MS)
    }

    /** Thiet bi chua hien tren trang: mo "See all" roi moi cuon. Luon hen lan quet sau. */
    private fun maybeRevealBluetoothTarget(root: AccessibilityNodeInfo) {
        if (!BluetoothSyncSession.wasSeeAllClicked(this)) {
            val seeAll = findFirstExactNode(root, BLUETOOTH_SEE_ALL_LABELS)
            if (seeAll != null && clickNodeOrClickableParent(seeAll)) {
                BluetoothSyncSession.markSeeAllClicked(this)
                requestFreshBluetoothState(900L)
                return
            }
        }
        val scrolled = maybeScrollForBluetoothTarget(root)
        requestFreshBluetoothState(if (scrolled) 550L else BLUETOOTH_RETRY_MS)
    }

    private fun scanBluetoothDisconnect(root: AccessibilityNodeInfo, target: String) {
        val targetNode = findTargetNode(root, target)

        // Trang chi tiet hoac hop thoai cua dung thiet bi (khong phai danh sach).
        if (targetNode != null && rowOf(targetNode) == null &&
            !BluetoothSyncSession.wasConfirmationClicked(this)
        ) {
            val disconnectButton = findFirstExactNode(root, BLUETOOTH_DISCONNECT_LABELS)
            if ((disconnectButton != null && clickNodeOrClickableParent(disconnectButton)) ||
                maybeClickBluetoothGenericConfirmation(root, target, BLUETOOTH_DISCONNECT_CUES)
            ) {
                BluetoothSyncSession.markConfirmationClicked(this)
                requestFreshBluetoothState(1_100L)
                return
            }
        }

        // Sau khi da bam Disconnect, khong thuc hien them click nao. Chi doi UI/API
        // cap nhat; scanBluetooth() se xac nhan roi ket thuc.
        if (BluetoothSyncSession.wasConfirmationClicked(this)) {
            requestFreshBluetoothState(BLUETOOTH_RETRY_MS)
            return
        }

        if (targetNode == null) {
            maybeRevealBluetoothTarget(root)
            return
        }

        // Luon uu tien nut Settings/banh rang nam cung dong thiet bi Bluetooth muc tieu.
        // Khong duoc bo qua buoc nay chi vi A2DP API bao DISCONNECTED.
        if (!BluetoothSyncSession.wasDetailsClicked(this) &&
            clickBluetoothDetailsControl(targetNode)
        ) {
            BluetoothSyncSession.markDetailsClicked(this)
            requestFreshBluetoothState(900L)
            return
        }

        // Cho trang Device details co thoi gian mo sau khi bam banh rang. Neu
        // Accessibility event den som, khong duoc bam vao ten thiet bi ngay lap tuc.
        if (BluetoothSyncSession.wasDetailsClicked(this) &&
            !BluetoothSyncSession.wasRowClicked(this) &&
            SessionClock.now() - BluetoothSyncSession.targetClickedAt(this) <
            BLUETOOTH_DETAILS_SETTLE_MS
        ) {
            requestFreshBluetoothState(450L)
            return
        }

        // Phuong an du phong cho firmware khong expose icon banh rang. Chi thu
        // bam dong thiet bi sau khi da cho nut details mo xong.
        // Chi bam khi dong ghi ro dang ket noi, neu khong se vo tinh noi lai.
        if (!BluetoothSyncSession.wasRowClicked(this) &&
            rowStatus(root, target) == LinkStatus.CONNECTED &&
            clickNodeOrClickableParent(targetNode)
        ) {
            BluetoothSyncSession.markRowClicked(this)
            requestFreshBluetoothState(900L)
            return
        }

        requestFreshBluetoothState(BLUETOOTH_RETRY_MS)
    }

    /** Bam banh rang nam TRONG dong cua dung thiet bi, khong lay cua dong ben canh. */
    private fun clickBluetoothDetailsControl(targetNode: AccessibilityNodeInfo): Boolean {
        val row = rowOf(targetNode) ?: return false
        val rowRect = Rect().also(row::getBoundsInScreen)
        val targetRect = Rect().also(targetNode::getBoundsInScreen)

        // Tren mot so ROM banh rang la node anh em cua vung bam duoc.
        val container = row.parent ?: row
        val controls = allNodes(container).filter { node ->
            val bounds = Rect().also(node::getBoundsInScreen)
            node != row && node != targetNode && node.isEnabled && !bounds.isEmpty &&
                bounds.centerY() in rowRect.top..rowRect.bottom &&
                bounds.height() <= rowRect.height()
        }

        val labeled = controls.firstOrNull { node ->
            val values = listOfNotNull(
                node.text?.toString(),
                node.contentDescription?.toString(),
                node.viewIdResourceName
            )
            values.any { value ->
                BLUETOOTH_DETAILS_LABELS.any { value.contains(it, ignoreCase = true) }
            }
        }
        // Dung lai truoc khi leo len chinh dong thiet bi.
        var control = labeled
        while (control != null && control != row && control != container) {
            if (control.isClickable) return clickControl(control, targetNode)
            control = control.parent
        }

        val geometric = controls
            .filter { it.isClickable && Rect().also(it::getBoundsInScreen).left >= targetRect.right }
            .maxByOrNull { Rect().also(it::getBoundsInScreen).centerX() }
        return geometric != null && clickControl(geometric, targetNode)
    }

    private fun clickControl(
        control: AccessibilityNodeInfo,
        targetNode: AccessibilityNodeInfo
    ): Boolean {
        val clicked = control.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        if (clicked) DiagnosticRecorder.clicked(this, control, targetNode)
        return clicked
    }

    private fun maybeScrollForBluetoothTarget(root: AccessibilityNodeInfo): Boolean {
        if (BluetoothSyncSession.scrollCount(this) >= MAX_BLUETOOTH_SCROLLS) return false

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var inspected = 0
        while (queue.isNotEmpty() && inspected < MAX_TEXT_NODES) {
            val node = queue.removeFirst()
            inspected++
            if (node.isScrollable && node.isEnabled) {
                val scrolled = node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                if (scrolled) {
                    BluetoothSyncSession.incrementScrollCount(this)
                    return true
                }
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(queue::add)
            }
        }
        return false
    }

    private fun maybeClickBluetoothGenericConfirmation(
        root: AccessibilityNodeInfo,
        target: String,
        cueLabels: List<String>
    ): Boolean {
        val texts = collectTexts(root)
        val hasTarget = texts.any {
            normalizeDeviceName(it).contains(normalizeDeviceName(target))
        }
        val hasCue = texts.any { text ->
            cueLabels.any { cue -> containsBluetoothActionCue(text, cue) }
        }
        if (!hasTarget || !hasCue) return false

        val confirm = findFirstExactNode(root, BLUETOOTH_GENERIC_CONFIRM_LABELS) ?: return false
        return clickNodeOrClickableParent(confirm)
    }


    private fun containsBluetoothActionCue(text: String, cue: String): Boolean {
        val cleanText = text.trim()
        return when (cue.lowercase()) {
            "connect" -> Regex("(?i)\\bconnect\\b").containsMatchIn(cleanText)
            "disconnect" -> Regex("(?i)\\bdisconnect\\b").containsMatchIn(cleanText)
            else -> cleanText.contains(cue, ignoreCase = true)
        }
    }

    private fun requestFreshBluetoothState(delayMs: Long) {
        lastBluetoothState = null
        // Giu dung thoi gian cho: su kien giao dien den som khong duoc quet chen vao.
        handler.removeCallbacks(scanRunnable)
        scanScheduled = true
        handler.postDelayed(scanRunnable, delayMs)
    }

    private fun completeBluetoothSync() {
        val mode = BluetoothSyncSession.mode(this)
        val hudConnected = BluetoothSyncSession.hudConnected(this)
        BootGuard.mark(this, "Bluetooth xong")
        Coordinator.note(this, "Bluetooth xong")

        if (mode == BluetoothSyncSession.Mode.CONNECT) {
            val volumeSet = BluetoothHelper.setMediaVolumeToMaximum(this)
            if (!volumeSet) {
                Toast.makeText(
                    this,
                    R.string.bluetooth_volume_max_failed,
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        BluetoothSyncSession.clear(this)
        lastBluetoothState = null
        bluetoothStateQueryInFlight = false
        finishWholeOperation(
            connected = hudConnected,
            afterBluetoothConnect = mode == BluetoothSyncSession.Mode.CONNECT
        )
    }

    private fun handleBluetoothTimeout() {
        val mode = BluetoothSyncSession.mode(this)
        val target = BluetoothSyncSession.target(this)
            .ifBlank { AppPreferences.getBluetoothDeviceName(this) }
        val hudConnected = BluetoothSyncSession.hudConnected(this)

        DiagnosticLog.log(this, "BT_TIMEOUT mode=$mode target=$target")
        BluetoothSyncSession.clear(this)
        lastBluetoothState = null
        bluetoothStateQueryInFlight = false

        Toast.makeText(
            this,
            getString(
                if (mode == BluetoothSyncSession.Mode.CONNECT) {
                    R.string.bluetooth_connect_timeout
                } else {
                    R.string.bluetooth_disconnect_timeout
                },
                target
            ),
            Toast.LENGTH_LONG
        ).show()

        Coordinator.note(this, "Bluetooth không phản hồi, bỏ qua")
        finishWholeOperation(hudConnected)
    }

    // ---------------------------------------------------------------------
    // COMMON ACCESSIBILITY HELPERS
    // ---------------------------------------------------------------------

    private fun findTargetNode(
        root: AccessibilityNodeInfo,
        targetName: String
    ): AccessibilityNodeInfo? {
        val target = normalizeDeviceName(targetName)
        if (target.isEmpty()) return null
        var partial: AccessibilityNodeInfo? = null
        for (node in allNodes(root)) {
            for (value in listOfNotNull(node.text, node.contentDescription)) {
                val name = normalizeDeviceName(value.toString())
                if (name == target) return node
                if (partial == null && name.contains(target)) partial = node
            }
        }
        return partial
    }

    private fun normalizeDeviceName(value: String): String =
        value.uppercase()
            .replace("–", "-")
            .replace("—", "-")
            .replace(Regex("\\s+"), "")

    private fun findFirstExactNode(
        root: AccessibilityNodeInfo,
        labels: List<String>
    ): AccessibilityNodeInfo? {
        for (label in labels) {
            val node = findExactNode(root, label)
            if (node != null) return node
        }
        return null
    }

    private fun findExactNode(
        root: AccessibilityNodeInfo,
        expectedText: String
    ): AccessibilityNodeInfo? {
        val candidates = root.findAccessibilityNodeInfosByText(expectedText)
        return candidates.firstOrNull { node ->
            node.text?.toString()?.trim().equals(expectedText, ignoreCase = true) ||
                node.contentDescription?.toString()?.trim()
                    .equals(expectedText, ignoreCase = true)
        }
    }

    private fun findConnectedStatusNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? =
        allNodes(root).firstOrNull { node ->
            LinkStatus.parse(node.text?.toString().orEmpty()) == LinkStatus.CONNECTED
        }

    private fun clickNodeOrClickableParent(startNode: AccessibilityNodeInfo): Boolean {
        var node: AccessibilityNodeInfo? = startNode
        var level = 0

        while (node != null && level <= MAX_PARENT_LEVELS) {
            if (node.isEnabled && node.isClickable &&
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            ) {
                DiagnosticRecorder.clicked(this, node, startNode)
                return true
            }
            node = node.parent
            level++
        }
        return false
    }

    private fun collectTexts(root: AccessibilityNodeInfo): List<String> =
        allNodes(root)
            .flatMap { listOf(it.text, it.contentDescription) }
            .mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }

    private fun finishWholeOperation(
        connected: Boolean,
        afterBluetoothConnect: Boolean = false
    ) {
        Coordinator.onConnectionFinished(this, connected)

        if (afterBluetoothConnect &&
            AppPreferences.getPostBluetoothConnectAction(this) ==
                AppPreferences.PostBluetoothConnectAction.OPEN_APP
        ) {
            openConfiguredAppAfterBluetooth()
        } else {
            closeAllVisibleScreens()
        }
    }

    private fun openConfiguredAppAfterBluetooth() {
        val appName = AppPreferences.getPostBluetoothAppName(this)

        handler.postDelayed({
            val result = AppLauncher.launchByUserName(this, appName)
            if (!result.success) {
                Toast.makeText(
                    this,
                    getString(R.string.post_bt_app_not_found, appName),
                    Toast.LENGTH_LONG
                ).show()
                returnHome()
            }
        }, 650L)
    }

    private fun returnHome() {
        val hud = Hud.get(this)
        if (hud.isExtend) hud.homeOnCar() else performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun closeAllVisibleScreens() {
        handler.postDelayed(
            { returnHome() },
            650L
        )
    }

    private fun showSelectedMessageOnce(targetName: String) {
        if (selectedMessageShown) return
        selectedMessageShown = true
        Toast.makeText(
            this,
            getString(R.string.hud_selected, targetName),
            Toast.LENGTH_LONG
        ).show()
    }

    private fun showTimeoutMessageOnce(
        mode: AutoConnectSession.Mode,
        silent: Boolean,
        preferredTarget: String
    ) {
        if (timeoutMessageShown) return
        timeoutMessageShown = true
        val message = when {
            mode == AutoConnectSession.Mode.CONNECT && silent ->
                getString(R.string.silent_hud_not_found, preferredTarget)
            mode == AutoConnectSession.Mode.CONNECT ->
                getString(R.string.hud_not_found, preferredTarget)
            else ->
                getString(R.string.hud_disconnect_timeout)
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        private const val RETRY_INTERVAL_MS = 700L
        private const val BLUETOOTH_RETRY_MS = 800L
        private const val BLUETOOTH_UI_RETRY_MS = 500L
        private const val BLUETOOTH_UI_INITIAL_GRACE_MS = 900L
        private const val BLUETOOTH_UI_RELAUNCH_INTERVAL_MS = 1_600L
        private const val MAX_BLUETOOTH_SETTINGS_LAUNCHES = 5
        private const val BLUETOOTH_CONNECT_SETTLE_MS = 1_400L
        private const val BLUETOOTH_DISCONNECT_SETTLE_MS = 1_200L
        private const val BLUETOOTH_DETAILS_SETTLE_MS = 1_800L
        private const val MIN_STATE_CHECK_DELAY_MS = 1_500L
        private const val UI_ONLY_CONNECTED_MS = 4_000L
        private const val HUD_CONNECT_RETRY_MS = 8_000L
        private const val HUD_DISCONNECT_RETRY_MS = 4_000L
        private const val MAX_HUD_CLICKS = 5
        private const val CAST_RELAUNCH_INTERVAL_MS = 4_000L
        private const val STRANGE_PAGE_RELAUNCH_MS = 12_000L
        private const val MAX_CAST_LAUNCHES = 5
        private const val MAX_CAST_LAUNCHES_OUTSIDE_SETTINGS = 2
        private const val BLUETOOTH_CONNECT_RETRY_MS = 10_000L
        private const val MAX_BLUETOOTH_CLICKS = 3
        private const val BLUETOOTH_ALREADY_OFF_VISIBLE_MS = 3_000L
        private const val BLUETOOTH_ALREADY_OFF_HIDDEN_MS = 10_000L
        private const val MAX_ROW_PARENT_LEVELS = 4
        private const val MAX_PARENT_LEVELS = 7
        private const val MAX_TEXT_NODES = 600
        private const val MAX_HUD_SCROLLS = 5
        private const val MAX_BLUETOOTH_SCROLLS = 5

        private val HUD_CONNECT_CONFIRMATION_LABELS = listOf(
            "Kết nối",
            "Connect",
            "Bắt đầu ngay",
            "Start now",
            "Bắt đầu",
            "Start"
        )

        private val HUD_DISCONNECT_LABELS = listOf(
            "Ngắt kết nối",
            "Disconnect",
            "Dừng truyền",
            "Stop casting",
            "Dừng chiếu",
            "Stop mirroring"
        )

        private val HUD_CAST_ENTRY_LABELS = listOf(
            "Cast",
            "Screen cast",
            "Screen mirroring",
            "Wireless display",
            "Screencast",
            "Google Cast",
            "Truyền màn hình",
            "Chiếu màn hình",
            "Màn hình không dây"
        )

        private val CONNECTION_PREFERENCES_LABELS = listOf(
            "Connection preferences",
            "Connected device preferences",
            "Tùy chọn kết nối",
            "Tuỳ chọn kết nối",
            "Tùy chọn thiết bị đã kết nối",
            "Tuỳ chọn thiết bị đã kết nối"
        )


        private val BLUETOOTH_PAGE_TITLES = listOf(
            "Bluetooth",
            "Connected devices",
            "Device details",
            "Saved devices",
            "Pair new device",
            "Thiết bị đã kết nối",
            "Chi tiết thiết bị",
            "Thông tin chi tiết về thiết bị",
            "Thiết bị đã lưu",
            "Ghép nối thiết bị mới"
        )

        private val BLUETOOTH_SEE_ALL_LABELS = listOf("See all", "Xem tất cả")

        private val BLUETOOTH_CONNECT_LABELS = listOf(
            "Kết nối",
            "Connect",
            "Kết nối thiết bị",
            "Connect device",
            "Ghép nối và kết nối",
            "Pair & connect"
        )

        private val BLUETOOTH_DISCONNECT_LABELS = listOf(
            "Ngắt kết nối",
            "Disconnect",
            "Ngắt kết nối thiết bị",
            "Disconnect device"
        )

        private val BLUETOOTH_CONNECT_CUES = listOf(
            "Kết nối",
            "Connect"
        )

        private val BLUETOOTH_DISCONNECT_CUES = listOf(
            "Ngắt kết nối",
            "Disconnect"
        )

        private val BLUETOOTH_DETAILS_LABELS = listOf(
            "Settings",
            "Device settings",
            "Device details",
            "Details",
            "Cài đặt",
            "Chi tiết",
            "settings_button",
            "settings_icon",
            "gear"
        )

        private val BLUETOOTH_GENERIC_CONFIRM_LABELS = listOf(
            "OK",
            "Đồng ý",
            "Xác nhận",
            "Yes"
        )

    }
}
