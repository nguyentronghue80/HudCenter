package com.example.autocast

import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import com.hudcenter.app.HomeActivity
import com.hudcenter.app.Panel
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText

/** Noi HUD va Bluetooth: ten thiet bi, viec lam sau khi noi, cach ket noi luc khoi dong. */
class ConnectionPanel(host: HomeActivity) : Panel(host) {

    private lateinit var view: View

    private lateinit var switchAutoSelect: SwitchMaterial
    private lateinit var editPreferredHud: TextInputEditText
    private lateinit var spinnerFallbackDisplay: Spinner
    private lateinit var buttonRefreshDisplays: Button
    private lateinit var textDisplayScanStatus: TextView
    private lateinit var switchBluetoothSync: SwitchMaterial
    private lateinit var editBluetoothDeviceName: TextInputEditText
    private lateinit var textBluetoothDeviceStatus: TextView
    private lateinit var radioGroupPostBluetoothConnect: RadioGroup
    private lateinit var editPostBluetoothAppName: TextInputEditText
    private lateinit var radioGroupBootConnectMode: RadioGroup
    private lateinit var spinnerBootDelay: Spinner
    private lateinit var spinnerAutoClose: Spinner

    private val bootDelayValues = listOf(0, 5, 10, 20, 30)
    private val autoCloseValues = listOf(10, 15, 30, 60, 0)
    private val fallbackValues = mutableListOf<String>()

    private var updatingFallbackSpinner = false

    private lateinit var routeScanner: CastRouteScanner

    override fun createView(): View {
        view = host.layoutInflater.inflate(R.layout.panel_connection, null)
        routeScanner = CastRouteScanner(host, ::updateAvailableDisplays)
        bindViews()
        setupSpinners()
        loadSettings()
        setupListeners()
        return view
    }

    override fun onShow() {
        updateAutoSelectControls()
        updateBluetoothControls()
        routeScanner.start()
    }

    override fun onHide() {
        routeScanner.stop()
        savePreferredHudName()
        saveBluetoothDeviceName()
        savePostBluetoothAppName()
    }

    private fun getString(id: Int, vararg args: Any) = host.getString(id, *args)

    private fun bindViews() {
        switchAutoSelect = view.findViewById(R.id.switchAutoSelect)
        editPreferredHud = view.findViewById(R.id.editPreferredHud)
        spinnerFallbackDisplay = view.findViewById(R.id.spinnerFallbackDisplay)
        buttonRefreshDisplays = view.findViewById(R.id.buttonRefreshDisplays)
        textDisplayScanStatus = view.findViewById(R.id.textDisplayScanStatus)
        switchBluetoothSync = view.findViewById(R.id.switchBluetoothSync)
        editBluetoothDeviceName = view.findViewById(R.id.editBluetoothDeviceName)
        textBluetoothDeviceStatus = view.findViewById(R.id.textBluetoothDeviceStatus)
        radioGroupPostBluetoothConnect = view.findViewById(R.id.radioGroupPostBluetoothConnect)
        editPostBluetoothAppName = view.findViewById(R.id.editPostBluetoothAppName)
        radioGroupBootConnectMode = view.findViewById(R.id.radioGroupBootConnectMode)
        spinnerBootDelay = view.findViewById(R.id.spinnerBootDelay)
        spinnerAutoClose = view.findViewById(R.id.spinnerAutoClose)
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
            host,
            android.R.layout.simple_spinner_item,
            items
        ).apply {
            setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }

    private fun loadSettings() {
        switchAutoSelect.isChecked = AppPreferences.isAutoSelectEnabled(host)
        editPreferredHud.setText(AppPreferences.getPreferredHudName(host))
        switchBluetoothSync.isChecked = AppPreferences.isBluetoothSyncEnabled(host)
        editBluetoothDeviceName.setText(AppPreferences.getBluetoothDeviceName(host))
        editPostBluetoothAppName.setText(AppPreferences.getPostBluetoothAppName(host))
        val postBluetoothActionId = when (AppPreferences.getPostBluetoothConnectAction(host)) {
            AppPreferences.PostBluetoothConnectAction.OPEN_APP -> R.id.radioPostBluetoothOpenApp
            AppPreferences.PostBluetoothConnectAction.HOME -> R.id.radioPostBluetoothHome
        }
        radioGroupPostBluetoothConnect.check(postBluetoothActionId)

        val bootModeId = when (AppPreferences.getBootConnectMode(host)) {
            AppPreferences.BootConnectMode.AUTO_CONNECT_SILENT ->
                R.id.radioBootConnectSilent
            AppPreferences.BootConnectMode.ASK_BEFORE_CONNECT ->
                R.id.radioBootConnectAsk
        }
        radioGroupBootConnectMode.check(bootModeId)

        val delay = AppPreferences.getBootDelaySeconds(host)
        spinnerBootDelay.setSelection(bootDelayValues.indexOf(delay).coerceAtLeast(0))

        val close = AppPreferences.getAutoCloseSeconds(host)
        spinnerAutoClose.setSelection(autoCloseValues.indexOf(close).coerceAtLeast(0))
    }

    private fun setupListeners() {
        switchAutoSelect.setOnCheckedChangeListener { _, enabled ->
            AppPreferences.setAutoSelectEnabled(host, enabled)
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
                            host,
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
            AppPreferences.setBluetoothSyncEnabled(host, enabled)
            if (enabled && !BluetoothHelper.hasConnectPermission(host)) {
                host.permissions.requestBluetooth()
            } else {
                updateBluetoothControls()
            }
        }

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
            AppPreferences.setPostBluetoothConnectAction(host, action)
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

        radioGroupBootConnectMode.setOnCheckedChangeListener { _, checkedId ->
            val mode = when (checkedId) {
                R.id.radioBootConnectAsk ->
                    AppPreferences.BootConnectMode.ASK_BEFORE_CONNECT
                else ->
                    AppPreferences.BootConnectMode.AUTO_CONNECT_SILENT
            }
            AppPreferences.setBootConnectMode(host, mode)
        }

        spinnerBootDelay.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                AppPreferences.setBootDelaySeconds(
                    host,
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
                    host,
                    autoCloseValues[position]
                )
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }

    private fun updateAutoSelectControls() {
        val enabled = switchAutoSelect.isChecked
        editPreferredHud.isEnabled = enabled
        spinnerFallbackDisplay.isEnabled = enabled
        buttonRefreshDisplays.isEnabled = enabled
    }

    private fun updateBluetoothControls() {
        val permissionGranted = BluetoothHelper.hasConnectPermission(host)
        val featureEnabled = switchBluetoothSync.isChecked

        editBluetoothDeviceName.isEnabled = featureEnabled
        // Cho phep cau hinh truoc hanh dong sau Bluetooth ngay ca khi cong tac
        // dong bo Bluetooth dang tat. Chi logic dong bo moi phu thuoc cong tac.
        // RadioGroup va o nhap ten app phai luon tuong tac duoc tren Android box.
        radioGroupPostBluetoothConnect.isEnabled = true
        view.findViewById<View>(R.id.radioPostBluetoothHome).isEnabled = true
        view.findViewById<View>(R.id.radioPostBluetoothOpenApp).isEnabled = true
        editPostBluetoothAppName.isEnabled = true

        val target = AppPreferences.getBluetoothDeviceName(host)
        textBluetoothDeviceStatus.text = when {
            !featureEnabled -> getString(R.string.bluetooth_paired_note)
            !permissionGranted -> getString(R.string.bluetooth_permission_required)
            !BluetoothHelper.isBluetoothAvailable(host) -> getString(R.string.bluetooth_not_available)
            !BluetoothHelper.isBluetoothEnabled(host) -> getString(R.string.bluetooth_is_off)
            BluetoothHelper.findBondedDeviceByName(host, target) != null ->
                getString(R.string.bluetooth_device_paired, target)
            else -> getString(R.string.bluetooth_device_not_paired, target)
        }
    }

    private fun saveBluetoothDeviceName() {
        val value = editBluetoothDeviceName.text?.toString().orEmpty()
        AppPreferences.setBluetoothDeviceName(host, value)
        val normalized = AppPreferences.getBluetoothDeviceName(host)
        if (editBluetoothDeviceName.text?.toString() != normalized) {
            editBluetoothDeviceName.setText(normalized)
            editBluetoothDeviceName.setSelection(normalized.length)
        }
    }

    private fun savePostBluetoothAppName() {
        val value = editPostBluetoothAppName.text?.toString().orEmpty()
        AppPreferences.setPostBluetoothAppName(host, value)
        val normalized = AppPreferences.getPostBluetoothAppName(host)
        if (editPostBluetoothAppName.text?.toString() != normalized) {
            editPostBluetoothAppName.setText(normalized)
            editPostBluetoothAppName.setSelection(normalized.length)
        }
    }

    private fun savePreferredHudName() {
        val value = editPreferredHud.text?.toString().orEmpty()
        AppPreferences.setPreferredHudName(host, value)
        val normalized = AppPreferences.getPreferredHudName(host)
        if (editPreferredHud.text?.toString() != normalized) {
            editPreferredHud.setText(normalized)
            editPreferredHud.setSelection(normalized.length)
        }
    }

    private fun updateAvailableDisplays(routes: List<String>) {
        val savedFallback = AppPreferences.getFallbackHudName(host)
        val preferred = AppPreferences.getPreferredHudName(host)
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
}
