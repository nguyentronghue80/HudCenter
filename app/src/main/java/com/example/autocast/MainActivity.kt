package com.example.autocast

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText

class MainActivity : AppCompatActivity() {

    private lateinit var textPermissionStatus: TextView
    private lateinit var buttonGrantPermission: Button
    private lateinit var textAccessibilityStatus: TextView
    private lateinit var buttonEnableAccessibility: Button
    private lateinit var switchAutoSelect: SwitchMaterial
    private lateinit var editPreferredHud: TextInputEditText
    private lateinit var spinnerFallbackDisplay: Spinner
    private lateinit var buttonRefreshDisplays: Button
    private lateinit var textDisplayScanStatus: TextView
    private lateinit var switchBluetoothSync: SwitchMaterial
    private lateinit var editBluetoothDeviceName: TextInputEditText
    private lateinit var textBluetoothPermissionStatus: TextView
    private lateinit var textBluetoothDeviceStatus: TextView
    private lateinit var buttonBluetoothPermission: Button
    private lateinit var radioGroupPostBluetoothConnect: RadioGroup
    private lateinit var editPostBluetoothAppName: TextInputEditText
    private lateinit var switchAutoStart: SwitchMaterial
    private lateinit var radioGroupBootConnectMode: RadioGroup
    private lateinit var spinnerBootDelay: Spinner
    private lateinit var spinnerAutoClose: Spinner

    private val bootDelayValues = listOf(0, 5, 10, 20, 30)
    private val autoCloseValues = listOf(10, 15, 30, 60, 0)
    private val fallbackValues = mutableListOf<String>()

    private var waitingForAccessibilityResult = false
    private var setupDialogShown = false
    private var receiverRegistered = false
    private var firstResume = true
    private var initialConnectionState = false
    private var updatingFallbackSpinner = false

    private val bluetoothPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // V2.7.4: khong tat tinh nang Bluetooth neu ROM khong cap
            // BLUETOOTH_CONNECT. Accessibility van co the thao tac truc tiep tren
            // Settings; permission chi giup doc trang thai API chinh xac hon.
            if (!granted && switchBluetoothSync.isChecked) {
                Toast.makeText(
                    this,
                    R.string.bluetooth_permission_denied_ui_fallback,
                    Toast.LENGTH_LONG
                ).show()
            }
            updateBluetoothControls()
        }

    private val stateHandler = Handler(Looper.getMainLooper())
    private val stateMonitor = object : Runnable {
        override fun run() {
            val currentConnected = ConnectionStateDetector.detect(this@MainActivity).connected
            if (currentConnected != initialConnectionState) {
                finishAndRemoveTask()
                return
            }
            stateHandler.postDelayed(this, CONNECTION_STATE_POLL_MS)
        }
    }

    private lateinit var routeScanner: CastRouteScanner

    private val operationFinishedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == OperationSignals.ACTION_OPERATION_FINISHED) {
                finishAndRemoveTask()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        ActivityRegistry.registerSettings(this)

        initialConnectionState = ConnectionStateDetector.detect(this).connected
        routeScanner = CastRouteScanner(this, ::updateAvailableDisplays)

        bindViews()
        setupSpinners()
        loadSettings()
        setupListeners()
        DiagnosticExporter.bind(this)

        findViewById<TextView>(R.id.textVersion).text =
            getString(R.string.version_format, BuildConfig.VERSION_NAME)
    }

    override fun onDestroy() {
        ActivityRegistry.unregisterSettings(this)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                operationFinishedReceiver,
                IntentFilter(OperationSignals.ACTION_OPERATION_FINISHED),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        routeScanner.start()
        stateHandler.postDelayed(stateMonitor, CONNECTION_STATE_POLL_MS)
    }

    override fun onResume() {
        super.onResume()
        updateOverlayPermissionStatus()
        updateAccessibilityStatus()
        updateAutoSelectControls()
        updateBluetoothControls()

        if (!firstResume) {
            val currentConnected = ConnectionStateDetector.detect(this).connected
            if (currentConnected != initialConnectionState) {
                finishAndRemoveTask()
                return
            }
        }
        firstResume = false

        handlePendingOperation()

        if (intent.getBooleanExtra(EXTRA_SHOW_ACCESSIBILITY_SETUP, false)) {
            intent.removeExtra(EXTRA_SHOW_ACCESSIBILITY_SETUP)
            showAccessibilityExplanation()
        }
    }

    override fun onPause() {
        savePreferredHudName()
        saveBluetoothDeviceName()
        savePostBluetoothAppName()
        super.onPause()
    }

    override fun onStop() {
        stateHandler.removeCallbacks(stateMonitor)
        routeScanner.stop()
        if (receiverRegistered) {
            unregisterReceiver(operationFinishedReceiver)
            receiverRegistered = false
        }
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        savePreferredHudName()
        saveBluetoothDeviceName()
        savePostBluetoothAppName()
        val returnToPrompt = intent.getBooleanExtra(EXTRA_RETURN_TO_PROMPT, false)
        val promptIntent = if (returnToPrompt) {
            PromptActivity.createIntent(
                context = this,
                source = PromptActivity.Source.MANUAL,
                applyConfiguredDelay = false
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        } else {
            null
        }
        finish()
        promptIntent?.let(::startActivity)
    }

    private fun bindViews() {
        textPermissionStatus = findViewById(R.id.textPermissionStatus)
        buttonGrantPermission = findViewById(R.id.buttonGrantPermission)
        textAccessibilityStatus = findViewById(R.id.textAccessibilityStatus)
        buttonEnableAccessibility = findViewById(R.id.buttonEnableAccessibility)
        switchAutoSelect = findViewById(R.id.switchAutoSelect)
        editPreferredHud = findViewById(R.id.editPreferredHud)
        spinnerFallbackDisplay = findViewById(R.id.spinnerFallbackDisplay)
        buttonRefreshDisplays = findViewById(R.id.buttonRefreshDisplays)
        textDisplayScanStatus = findViewById(R.id.textDisplayScanStatus)
        switchBluetoothSync = findViewById(R.id.switchBluetoothSync)
        editBluetoothDeviceName = findViewById(R.id.editBluetoothDeviceName)
        textBluetoothPermissionStatus = findViewById(R.id.textBluetoothPermissionStatus)
        textBluetoothDeviceStatus = findViewById(R.id.textBluetoothDeviceStatus)
        buttonBluetoothPermission = findViewById(R.id.buttonBluetoothPermission)
        radioGroupPostBluetoothConnect = findViewById(R.id.radioGroupPostBluetoothConnect)
        editPostBluetoothAppName = findViewById(R.id.editPostBluetoothAppName)
        switchAutoStart = findViewById(R.id.switchAutoStart)
        radioGroupBootConnectMode = findViewById(R.id.radioGroupBootConnectMode)
        spinnerBootDelay = findViewById(R.id.spinnerBootDelay)
        spinnerAutoClose = findViewById(R.id.spinnerAutoClose)
    }

    private fun setupSpinners() {
        spinnerBootDelay.adapter = createSpinnerAdapter(
            listOf(
                getString(R.string.delay_0),
                getString(R.string.delay_5),
                getString(R.string.delay_10),
                getString(R.string.delay_20),
                getString(R.string.delay_30)
            )
        )
        spinnerAutoClose.adapter = createSpinnerAdapter(
            listOf(
                getString(R.string.close_10),
                getString(R.string.close_15),
                getString(R.string.close_30),
                getString(R.string.close_60),
                getString(R.string.close_never)
            )
        )
        updateAvailableDisplays(emptyList())
    }

    private fun createSpinnerAdapter(items: List<String>): ArrayAdapter<String> {
        return ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            items
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }

    private fun loadSettings() {
        switchAutoSelect.isChecked = AppPreferences.isAutoSelectEnabled(this)
        editPreferredHud.setText(AppPreferences.getPreferredHudName(this))
        switchBluetoothSync.isChecked = AppPreferences.isBluetoothSyncEnabled(this)
        editBluetoothDeviceName.setText(AppPreferences.getBluetoothDeviceName(this))
        editPostBluetoothAppName.setText(AppPreferences.getPostBluetoothAppName(this))
        val postBluetoothActionId = when (AppPreferences.getPostBluetoothConnectAction(this)) {
            AppPreferences.PostBluetoothConnectAction.OPEN_APP -> R.id.radioPostBluetoothOpenApp
            AppPreferences.PostBluetoothConnectAction.HOME -> R.id.radioPostBluetoothHome
        }
        radioGroupPostBluetoothConnect.check(postBluetoothActionId)
        switchAutoStart.isChecked = AppPreferences.isAutoStartEnabled(this)

        val bootModeId = when (AppPreferences.getBootConnectMode(this)) {
            AppPreferences.BootConnectMode.AUTO_CONNECT_SILENT ->
                R.id.radioBootConnectSilent
            AppPreferences.BootConnectMode.ASK_BEFORE_CONNECT ->
                R.id.radioBootConnectAsk
        }
        radioGroupBootConnectMode.check(bootModeId)

        val delay = AppPreferences.getBootDelaySeconds(this)
        spinnerBootDelay.setSelection(bootDelayValues.indexOf(delay).coerceAtLeast(0))

        val close = AppPreferences.getAutoCloseSeconds(this)
        spinnerAutoClose.setSelection(autoCloseValues.indexOf(close).coerceAtLeast(0))
    }

    private fun setupListeners() {
        buttonGrantPermission.setOnClickListener { requestOverlayPermission() }
        buttonEnableAccessibility.setOnClickListener { showAccessibilityExplanation() }

        switchAutoSelect.setOnCheckedChangeListener { _, enabled ->
            AppPreferences.setAutoSelectEnabled(this, enabled)
            updateAutoSelectControls()
        }

        editPreferredHud.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                savePreferredHudName()
                editPreferredHud.clearFocus()
                true
            } else {
                false
            }
        }
        editPreferredHud.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) savePreferredHudName()
        }

        spinnerFallbackDisplay.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    if (updatingFallbackSpinner) return
                    if (position in fallbackValues.indices) {
                        AppPreferences.setFallbackHudName(
                            this@MainActivity,
                            fallbackValues[position]
                        )
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }

        buttonRefreshDisplays.setOnClickListener {
            textDisplayScanStatus.text = getString(R.string.scanning_displays)
            routeScanner.refresh()
        }

        switchBluetoothSync.setOnCheckedChangeListener { _, enabled ->
            AppPreferences.setBluetoothSyncEnabled(this, enabled)
            if (enabled && !BluetoothHelper.hasConnectPermission(this)) {
                requestBluetoothPermission()
            } else {
                updateBluetoothControls()
            }
        }

        buttonBluetoothPermission.setOnClickListener { requestBluetoothPermission() }

        editBluetoothDeviceName.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                saveBluetoothDeviceName()
                editBluetoothDeviceName.clearFocus()
                true
            } else {
                false
            }
        }
        editBluetoothDeviceName.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                saveBluetoothDeviceName()
                updateBluetoothControls()
            }
        }

        radioGroupPostBluetoothConnect.setOnCheckedChangeListener { _, checkedId ->
            val action = when (checkedId) {
                R.id.radioPostBluetoothOpenApp ->
                    AppPreferences.PostBluetoothConnectAction.OPEN_APP
                else ->
                    AppPreferences.PostBluetoothConnectAction.HOME
            }
            AppPreferences.setPostBluetoothConnectAction(this, action)
            updateBluetoothControls()
        }

        editPostBluetoothAppName.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                savePostBluetoothAppName()
                editPostBluetoothAppName.clearFocus()
                true
            } else {
                false
            }
        }
        editPostBluetoothAppName.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) savePostBluetoothAppName()
        }

        switchAutoStart.setOnCheckedChangeListener { _, enabled ->
            AppPreferences.setAutoStartEnabled(this, enabled)
        }

        radioGroupBootConnectMode.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.radioBootConnectAsk ->
                    AppPreferences.BootConnectMode.ASK_BEFORE_CONNECT
                else ->
                    AppPreferences.BootConnectMode.AUTO_CONNECT_SILENT
            }
            AppPreferences.setBootConnectMode(this, mode)
        }

        spinnerBootDelay.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                AppPreferences.setBootDelaySeconds(
                    this@MainActivity,
                    bootDelayValues[position]
                )
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        spinnerAutoClose.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                AppPreferences.setAutoCloseSeconds(
                    this@MainActivity,
                    autoCloseValues[position]
                )
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun updateOverlayPermissionStatus() {
        val granted = Settings.canDrawOverlays(this)
        textPermissionStatus.text = getString(
            if (granted) R.string.overlay_permission_granted
            else R.string.overlay_permission_missing
        )
        textPermissionStatus.setBackgroundResource(
            if (granted) R.drawable.bg_status_granted
            else R.drawable.bg_status_missing
        )
        buttonGrantPermission.isEnabled = !granted
        buttonGrantPermission.text = getString(
            if (granted) R.string.overlay_permission_granted
            else R.string.grant_permission
        )
    }

    private fun updateAccessibilityStatus() {
        val enabled = AccessibilityHelper.isHudServiceEnabled(this)
        textAccessibilityStatus.text = getString(
            if (enabled) R.string.accessibility_enabled
            else R.string.accessibility_disabled
        )
        textAccessibilityStatus.setBackgroundResource(
            if (enabled) R.drawable.bg_status_granted
            else R.drawable.bg_status_missing
        )
        buttonEnableAccessibility.text = getString(
            if (enabled) R.string.open_accessibility_settings
            else R.string.enable_accessibility
        )
    }

    private fun updateAutoSelectControls() {
        val enabled = switchAutoSelect.isChecked
        editPreferredHud.isEnabled = enabled
        spinnerFallbackDisplay.isEnabled = enabled
        buttonRefreshDisplays.isEnabled = enabled
    }

    private fun updateBluetoothControls() {
        val permissionGranted = BluetoothHelper.hasConnectPermission(this)
        val featureEnabled = switchBluetoothSync.isChecked

        textBluetoothPermissionStatus.text = getString(
            if (permissionGranted) R.string.bluetooth_permission_granted
            else R.string.bluetooth_permission_missing
        )
        textBluetoothPermissionStatus.setBackgroundResource(
            if (permissionGranted) R.drawable.bg_status_granted
            else R.drawable.bg_status_missing
        )
        buttonBluetoothPermission.isEnabled = !permissionGranted
        buttonBluetoothPermission.text = getString(
            if (permissionGranted) R.string.bluetooth_permission_granted
            else R.string.grant_bluetooth_permission
        )

        editBluetoothDeviceName.isEnabled = featureEnabled
        // Cho phep cau hinh truoc hanh dong sau Bluetooth ngay ca khi cong tac
        // dong bo Bluetooth dang tat. Chi logic dong bo moi phu thuoc cong tac.
        // RadioGroup va o nhap ten app phai luon tuong tac duoc tren Android box.
        radioGroupPostBluetoothConnect.isEnabled = true
        findViewById<View>(R.id.radioPostBluetoothHome).isEnabled = true
        findViewById<View>(R.id.radioPostBluetoothOpenApp).isEnabled = true
        editPostBluetoothAppName.isEnabled = true

        val target = AppPreferences.getBluetoothDeviceName(this)
        textBluetoothDeviceStatus.text = when {
            !featureEnabled -> getString(R.string.bluetooth_paired_note)
            !permissionGranted -> getString(R.string.bluetooth_permission_required)
            !BluetoothHelper.isBluetoothAvailable(this) -> getString(R.string.bluetooth_not_available)
            !BluetoothHelper.isBluetoothEnabled(this) -> getString(R.string.bluetooth_is_off)
            BluetoothHelper.findBondedDeviceByName(this, target) != null ->
                getString(R.string.bluetooth_device_paired, target)
            else -> getString(R.string.bluetooth_device_not_paired, target)
        }
    }

    private fun requestBluetoothPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            updateBluetoothControls()
            return
        }
        if (BluetoothHelper.hasConnectPermission(this)) {
            updateBluetoothControls()
            return
        }
        bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }

    private fun saveBluetoothDeviceName() {
        val value = editBluetoothDeviceName.text?.toString().orEmpty()
        AppPreferences.setBluetoothDeviceName(this, value)
        val normalized = AppPreferences.getBluetoothDeviceName(this)
        if (editBluetoothDeviceName.text?.toString() != normalized) {
            editBluetoothDeviceName.setText(normalized)
            editBluetoothDeviceName.setSelection(normalized.length)
        }
    }

    private fun savePostBluetoothAppName() {
        val value = editPostBluetoothAppName.text?.toString().orEmpty()
        AppPreferences.setPostBluetoothAppName(this, value)
        val normalized = AppPreferences.getPostBluetoothAppName(this)
        if (editPostBluetoothAppName.text?.toString() != normalized) {
            editPostBluetoothAppName.setText(normalized)
            editPostBluetoothAppName.setSelection(normalized.length)
        }
    }

    private fun savePreferredHudName() {
        val value = editPreferredHud.text?.toString().orEmpty()
        AppPreferences.setPreferredHudName(this, value)
        val normalized = AppPreferences.getPreferredHudName(this)
        if (editPreferredHud.text?.toString() != normalized) {
            editPreferredHud.setText(normalized)
            editPreferredHud.setSelection(normalized.length)
        }
    }

    private fun updateAvailableDisplays(routes: List<String>) {
        val savedFallback = AppPreferences.getFallbackHudName(this)
        val preferred = AppPreferences.getPreferredHudName(this)
        val values = linkedSetOf<String>()
        if (savedFallback.isNotBlank()) values.add(savedFallback)
        routes.filterNot { it.equals(preferred, ignoreCase = true) }.forEach(values::add)

        fallbackValues.clear()
        fallbackValues.add("")
        fallbackValues.addAll(values)

        val labels = mutableListOf(getString(R.string.fallback_manual_selection))
        labels.addAll(values)
        updatingFallbackSpinner = true
        spinnerFallbackDisplay.adapter = createSpinnerAdapter(labels)

        val selectedIndex = fallbackValues.indexOf(savedFallback).coerceAtLeast(0)
        spinnerFallbackDisplay.setSelection(selectedIndex, false)
        spinnerFallbackDisplay.post { updatingFallbackSpinner = false }

        textDisplayScanStatus.text = if (routes.isEmpty()) {
            getString(R.string.no_displays_found)
        } else {
            getString(R.string.displays_found_count, routes.size)
        }
    }

    private fun requestOverlayPermission() {
        val permissionIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(permissionIntent)
        } catch (_: Exception) {
            openApplicationDetails()
        }
    }

    private fun showAccessibilityExplanation() {
        if (setupDialogShown) return
        setupDialogShown = true

        AlertDialog.Builder(this)
            .setTitle(R.string.accessibility_required_title)
            .setMessage(
                getString(
                    R.string.accessibility_required_message,
                    AppPreferences.getPreferredHudName(this)
                )
            )
            .setNegativeButton(R.string.cancel) { _, _ ->
                setupDialogShown = false
                AppPreferences.clearPendingOperation(this)
            }
            .setPositiveButton(R.string.open_accessibility_settings) { _, _ ->
                setupDialogShown = false
                waitingForAccessibilityResult = true
                openAccessibilitySettings()
            }
            .setOnCancelListener {
                setupDialogShown = false
                AppPreferences.clearPendingOperation(this)
            }
            .show()
    }

    private fun openAccessibilitySettings() {
        try {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, R.string.cannot_open_settings, Toast.LENGTH_LONG).show()
        }
    }

    private fun handlePendingOperation() {
        val pendingMode = AppPreferences.getPendingOperation(this) ?: return

        if (AccessibilityHelper.isHudServiceEnabled(this)) {
            AppPreferences.clearPendingOperation(this)
            waitingForAccessibilityResult = false
            when (pendingMode) {
                AutoConnectSession.Mode.CONNECT ->
                    CastSettingsLauncher.openAndStartConnect(this)
                AutoConnectSession.Mode.DISCONNECT -> {
                    val connectedName = ConnectionStateDetector.detect(this).displayName
                    CastSettingsLauncher.openAndStartDisconnect(this, connectedName)
                }
            }
            finishAndRemoveTask()
            return
        }

        if (waitingForAccessibilityResult) {
            waitingForAccessibilityResult = false
            AppPreferences.clearPendingOperation(this)
            Toast.makeText(this, R.string.accessibility_not_enabled, Toast.LENGTH_LONG).show()
        }
    }

    private fun openApplicationDetails() {
        val settingsIntent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(settingsIntent)
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    companion object {
        private const val EXTRA_SHOW_ACCESSIBILITY_SETUP = "show_accessibility_setup"
        private const val EXTRA_RETURN_TO_PROMPT = "return_to_prompt"
        private const val CONNECTION_STATE_POLL_MS = 1_500L

        fun createSettingsIntent(
            context: Context,
            returnToPrompt: Boolean = true,
            showAccessibilitySetup: Boolean = false
        ): Intent {
            return Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_RETURN_TO_PROMPT, returnToPrompt)
                putExtra(EXTRA_SHOW_ACCESSIBILITY_SETUP, showAccessibilitySetup)
            }
        }
    }
}
