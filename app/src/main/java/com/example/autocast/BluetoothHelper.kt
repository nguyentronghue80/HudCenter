package com.example.autocast

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.util.concurrent.atomic.AtomicBoolean

object BluetoothHelper {

    enum class A2dpState {
        CONNECTED,
        DISCONNECTED,
        UNKNOWN
    }

    fun hasConnectPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
    }

    fun adapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun isBluetoothAvailable(context: Context): Boolean = adapter(context) != null

    fun isBluetoothEnabled(context: Context): Boolean {
        if (!hasConnectPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return false
        }
        return runCatching { adapter(context)?.isEnabled == true }.getOrDefault(false)
    }

    fun findBondedDeviceByName(context: Context, targetName: String): BluetoothDevice? {
        if (!hasConnectPermission(context)) return null
        val adapter = adapter(context) ?: return null
        val normalized = normalize(targetName)
        return try {
            adapter.bondedDevices.firstOrNull { device ->
                device.bondState == BluetoothDevice.BOND_BONDED &&
                    normalize(device.name.orEmpty()) == normalized
            }
        } catch (_: SecurityException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    /**
     * Hoi trang thai ket noi A2DP bang API cong khai. Android 13 yeu cau
     * BLUETOOTH_CONNECT. Ket qua UNKNOWN chi co nghia la he thong khong tra loi
     * duoc; AccessibilityService van co the tiep tuc dua tren giao dien Settings.
     */
    fun queryA2dpState(
        context: Context,
        targetName: String,
        callback: (A2dpState) -> Unit
    ) {
        if (!hasConnectPermission(context)) {
            callback(A2dpState.UNKNOWN)
            return
        }

        val appContext = context.applicationContext
        val adapter = adapter(appContext)
        if (adapter == null || !runCatching { adapter.isEnabled }.getOrDefault(false)) {
            callback(A2dpState.UNKNOWN)
            return
        }

        val normalizedTarget = normalize(targetName)
        val mainHandler = Handler(Looper.getMainLooper())
        val delivered = AtomicBoolean(false)
        var activeProxy: BluetoothProfile? = null

        fun closeProxy(proxy: BluetoothProfile?) {
            proxy ?: return
            runCatching { adapter.closeProfileProxy(BluetoothProfile.A2DP, proxy) }
        }

        fun finish(state: A2dpState) {
            if (!delivered.compareAndSet(false, true)) return
            mainHandler.removeCallbacksAndMessages(TIMEOUT_TOKEN)
            closeProxy(activeProxy)
            activeProxy = null
            if (Looper.myLooper() == Looper.getMainLooper()) {
                callback(state)
            } else {
                mainHandler.post { callback(state) }
            }
        }

        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile != BluetoothProfile.A2DP) return

                // Neu timeout da tra ket qua truoc khi profile den, dong proxy ngay
                // de khong giu ket noi dich vu Bluetooth khong can thiet.
                if (delivered.get()) {
                    closeProxy(proxy)
                    return
                }

                activeProxy = proxy
                val connected = try {
                    if (!hasConnectPermission(appContext)) {
                        finish(A2dpState.UNKNOWN)
                        return
                    }
                    proxy.connectedDevices.any { device ->
                        normalize(device.name.orEmpty()) == normalizedTarget
                    }
                } catch (_: SecurityException) {
                    null
                } catch (_: RuntimeException) {
                    null
                }

                finish(
                    when (connected) {
                        true -> A2dpState.CONNECTED
                        false -> A2dpState.DISCONNECTED
                        null -> A2dpState.UNKNOWN
                    }
                )
            }

            override fun onServiceDisconnected(profile: Int) {
                if (profile == BluetoothProfile.A2DP) {
                    finish(A2dpState.UNKNOWN)
                }
            }
        }

        val requested = runCatching {
            adapter.getProfileProxy(appContext, listener, BluetoothProfile.A2DP)
        }.getOrDefault(false)

        if (!requested) {
            finish(A2dpState.UNKNOWN)
            return
        }

        mainHandler.postAtTime(
            { finish(A2dpState.UNKNOWN) },
            TIMEOUT_TOKEN,
            android.os.SystemClock.uptimeMillis() + PROFILE_QUERY_TIMEOUT_MS
        )
    }


    /**
     * Kiem tra xem dung thiet bi Bluetooth co dang la mot audio output ma Android
     * dang expose hay khong. Tren mot so Android box, BluetoothA2dp.connectedDevices
     * co the tra ve rong trong khi Settings van hien thiet bi la "Active".
     * AudioManager la tin hieu bo sung de tranh ket luan nham da ngat ket noi.
     */
    fun isTargetBluetoothAudioOutputConnected(context: Context, targetName: String): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        val normalizedTarget = normalize(targetName)
        if (normalizedTarget.isBlank()) return false

        return runCatching {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { device ->
                val bluetoothType = when (device.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_HEARING_AID -> true
                    else -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER
                        } else {
                            false
                        }
                    }
                }
                if (!bluetoothType) return@any false

                val productName = normalize(device.productName?.toString().orEmpty())
                val address = normalize(runCatching { device.address }.getOrDefault(""))
                (productName.isNotBlank() &&
                    (productName.contains(normalizedTarget) || normalizedTarget.contains(productName))) ||
                    (address.isNotBlank() && address == normalizedTarget)
            }
        }.getOrDefault(false)
    }

    fun setMediaVolumeToMaximum(context: Context): Boolean {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false
        if (audioManager.isVolumeFixed) return false

        return runCatching {
            audioManager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                AudioManager.ADJUST_UNMUTE,
                0
            )
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, max, 0)
            true
        }.getOrDefault(false)
    }

    fun normalize(value: String): String =
        value.uppercase()
            .replace("–", "-")
            .replace("—", "-")
            .replace(Regex("\\s+"), "")

    private const val PROFILE_QUERY_TIMEOUT_MS = 1_600L
    private val TIMEOUT_TOKEN = Any()
}
