package com.zetarapower.monitor.bluetooth

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattService
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import com.clj.fastble.BleManager
import com.clj.fastble.callback.BleGattCallback
import com.clj.fastble.callback.BleMtuChangedCallback
import com.clj.fastble.data.BleDevice
import com.clj.fastble.exception.BleException
import com.zetarapower.monitor.diagnostics.ProtocolLogger

/**
 * BLE Auto-Reconnect Manager
 *
 * 3-layer reconnection system (mirrors iOS ZetaraManager):
 * Layer 1: Disconnect handler - saves MAC, starts periodic reconnect
 * Layer 2: Health monitor - periodic connection state checks
 * Layer 3: Screen-based checks - verify connection on activity resume
 */
object BleAutoReconnectManager {

    private const val PREFS_NAME = "ble_auto_reconnect"
    private const val KEY_LAST_MAC = "last_connected_mac"
    private const val KEY_LAST_DEVICE_NAME = "last_connected_name"
    private const val KEY_AUTO_RECONNECT_ENABLED = "auto_reconnect_enabled"

    private const val RECONNECT_INTERVAL_MS = 5000L
    private const val MAX_RECONNECT_ATTEMPTS = 24 // 24 * 5s = 2 minutes
    private const val HEALTH_CHECK_INTERVAL_MS = 3000L
    private const val MTU_SIZE = 510
    private const val POST_RECONNECT_DELAY_MS = 1500L

    private val handler = Handler(Looper.getMainLooper())
    private var prefs: SharedPreferences? = null

    private var reconnectAttempts = 0
    private var isReconnecting = false
    private var isHealthMonitorRunning = false
    private var isManualDisconnect = false

    // Callback for successful reconnection
    var onReconnected: ((BleDevice, ZetaraBleUUID?) -> Unit)? = null
    // Callback for disconnect notification
    var onDisconnected: (() -> Unit)? = null

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        ProtocolLogger.log("RECONNECT", "BleAutoReconnectManager initialized")
    }

    // ==================== Layer 1: Connection State Management ====================

    /**
     * Call when a device successfully connects.
     * Saves MAC for future reconnection.
     */
    fun onDeviceConnected(device: BleDevice) {
        val mac = device.mac ?: return
        val name = device.name ?: "Unknown"

        prefs?.edit()
            ?.putString(KEY_LAST_MAC, mac)
            ?.putString(KEY_LAST_DEVICE_NAME, name)
            ?.apply()

        isManualDisconnect = false
        reconnectAttempts = 0
        isReconnecting = false

        ProtocolLogger.log("RECONNECT", "Device saved for auto-reconnect: $name ($mac)")

        startHealthMonitor()
    }

    /**
     * Call when user manually disconnects (exit app, manual disconnect button).
     * Clears saved MAC - no auto-reconnect.
     */
    fun onManualDisconnect() {
        isManualDisconnect = true
        stopReconnectLoop()
        stopHealthMonitor()
        ProtocolLogger.log("RECONNECT", "Manual disconnect - auto-reconnect disabled")
    }

    /**
     * Call when connection is lost unexpectedly (BLE disconnect callback).
     * Starts auto-reconnect loop.
     */
    fun onConnectionLost(device: BleDevice?) {
        if (isManualDisconnect) {
            ProtocolLogger.log("RECONNECT", "Connection lost but manual disconnect flagged - skipping")
            return
        }

        val mac = device?.mac ?: getSavedMac()
        val name = device?.name ?: getSavedDeviceName() ?: "Unknown"

        if (mac == null) {
            ProtocolLogger.log("RECONNECT", "Connection lost but no MAC saved - cannot auto-reconnect")
            return
        }

        ProtocolLogger.log("RECONNECT", "Connection lost: $name ($mac) - starting auto-reconnect")
        onDisconnected?.invoke()
        startReconnectLoop(mac)
    }

    // ==================== Layer 2: Health Monitor ====================

    private val healthCheckRunnable = object : Runnable {
        override fun run() {
            checkConnectionHealth()
            handler.postDelayed(this, HEALTH_CHECK_INTERVAL_MS)
        }
    }

    private fun startHealthMonitor() {
        if (isHealthMonitorRunning) return
        isHealthMonitorRunning = true
        handler.postDelayed(healthCheckRunnable, HEALTH_CHECK_INTERVAL_MS)
        ProtocolLogger.log("HEALTH", "Health monitor started (${HEALTH_CHECK_INTERVAL_MS}ms interval)")
    }

    private fun stopHealthMonitor() {
        isHealthMonitorRunning = false
        handler.removeCallbacks(healthCheckRunnable)
        ProtocolLogger.log("HEALTH", "Health monitor stopped")
    }

    private fun checkConnectionHealth() {
        val devices = BleManager.getInstance().allConnectedDevice
        if (devices == null || devices.isEmpty()) {
            if (!isReconnecting && !isManualDisconnect) {
                val mac = getSavedMac()
                if (mac != null) {
                    ProtocolLogger.log("HEALTH", "No connected device detected - triggering reconnect for $mac")
                    onDisconnected?.invoke()
                    startReconnectLoop(mac)
                }
            }
            return
        }

        val device = devices[0]
        if (!BleManager.getInstance().isConnected(device)) {
            ProtocolLogger.log("HEALTH", "Device ${device.name} state is not connected - triggering reconnect")
            onDisconnected?.invoke()
            startReconnectLoop(device.mac)
        }
    }

    // ==================== Layer 3: Screen-based Check ====================

    /**
     * Call from Activity.onResume() to check and restore connection.
     */
    fun checkAndReconnectOnResume() {
        if (isManualDisconnect) return

        val devices = BleManager.getInstance().allConnectedDevice
        val isConnected = devices != null && devices.isNotEmpty() &&
                BleManager.getInstance().isConnected(devices[0])

        if (isConnected) {
            ProtocolLogger.log("RECONNECT", "onResume check: device is connected")
            return
        }

        val mac = getSavedMac()
        if (mac == null) {
            ProtocolLogger.log("RECONNECT", "onResume check: no saved MAC - skipping")
            return
        }

        if (isReconnecting) {
            ProtocolLogger.log("RECONNECT", "onResume check: reconnect already in progress")
            return
        }

        ProtocolLogger.log("RECONNECT", "onResume check: device not connected - starting reconnect for $mac")
        onDisconnected?.invoke()
        startReconnectLoop(mac)
    }

    // ==================== Reconnect Logic ====================

    private val reconnectRunnable = object : Runnable {
        override fun run() {
            performReconnect()
        }
    }

    private fun startReconnectLoop(mac: String) {
        if (isReconnecting) {
            ProtocolLogger.log("RECONNECT", "Reconnect loop already running - skipping")
            return
        }

        isReconnecting = true
        reconnectAttempts = 0
        stopHealthMonitor()

        ProtocolLogger.log("RECONNECT", "Starting reconnect loop for MAC: $mac")
        performReconnect()
    }

    private fun stopReconnectLoop() {
        isReconnecting = false
        reconnectAttempts = 0
        handler.removeCallbacks(reconnectRunnable)
        ProtocolLogger.log("RECONNECT", "Reconnect loop stopped")
    }

    private fun performReconnect() {
        val mac = getSavedMac()
        if (mac == null) {
            ProtocolLogger.log("RECONNECT", "No saved MAC - stopping reconnect")
            stopReconnectLoop()
            return
        }

        if (!BleManager.getInstance().isBlueEnable) {
            ProtocolLogger.log("RECONNECT", "Bluetooth disabled - waiting...")
            scheduleNextAttempt()
            return
        }

        // Check if already connected
        val devices = BleManager.getInstance().allConnectedDevice
        if (devices != null && devices.isNotEmpty() && BleManager.getInstance().isConnected(devices[0])) {
            ProtocolLogger.log("RECONNECT", "Already connected - stopping reconnect loop")
            stopReconnectLoop()
            startHealthMonitor()
            return
        }

        reconnectAttempts++
        if (reconnectAttempts > MAX_RECONNECT_ATTEMPTS) {
            ProtocolLogger.log("RECONNECT", "Max attempts ($MAX_RECONNECT_ATTEMPTS) reached - stopping")
            stopReconnectLoop()
            startHealthMonitor()
            return
        }

        ProtocolLogger.log("RECONNECT", "Attempt $reconnectAttempts/$MAX_RECONNECT_ATTEMPTS for MAC: $mac")

        try {
            BleManager.getInstance().connect(mac, object : BleGattCallback() {
                override fun onStartConnect() {
                    ProtocolLogger.log("RECONNECT", "Connection attempt started...")
                }

                override fun onConnectFail(bleDevice: BleDevice?, exception: BleException?) {
                    ProtocolLogger.log("RECONNECT", "Attempt $reconnectAttempts FAILED: ${exception?.description ?: "unknown"}")
                    scheduleNextAttempt()
                }

                override fun onConnectSuccess(
                    bleDevice: BleDevice?,
                    gatt: BluetoothGatt?,
                    status: Int
                ) {
                    if (bleDevice == null || gatt == null) {
                        ProtocolLogger.log("RECONNECT", "Connect success but device/gatt is null")
                        scheduleNextAttempt()
                        return
                    }

                    ProtocolLogger.log("RECONNECT", "Connected! Validating device: ${bleDevice.name ?: bleDevice.mac}")
                    validateAndSetupDevice(bleDevice, gatt)
                }

                override fun onDisConnected(
                    isActiveDisConnected: Boolean,
                    device: BleDevice?,
                    gatt: BluetoothGatt?,
                    status: Int
                ) {
                    val reason = if (isActiveDisConnected) "user initiated" else "connection lost"
                    ProtocolLogger.log("RECONNECT", "Disconnected during reconnect: $reason, status=$status")
                    if (!isActiveDisConnected && !isManualDisconnect) {
                        scheduleNextAttempt()
                    }
                }
            })
        } catch (e: Exception) {
            ProtocolLogger.log("RECONNECT", "Exception during connect: ${e.message}")
            scheduleNextAttempt()
        }
    }

    private fun scheduleNextAttempt() {
        if (!isReconnecting) return
        handler.postDelayed(reconnectRunnable, RECONNECT_INTERVAL_MS)
    }

    /**
     * Validate BLE device has correct service/characteristics, set MTU, then notify callback.
     * Mirrors ScanFragmentNew.checkZetaraBleDevice()
     */
    private fun validateAndSetupDevice(bleDevice: BleDevice, gatt: BluetoothGatt) {
        var connectedService: BluetoothGattService? = null
        var connectedBleUUID: ZetaraBleUUID? = null

        for (bleUUID in BleUUIDs.serviceUUIDArray) {
            connectedService = gatt.getService(bleUUID.primaryServiceUUID)
            if (connectedService != null) {
                connectedBleUUID = bleUUID
                break
            }
        }

        if (connectedService == null || connectedBleUUID == null) {
            ProtocolLogger.log("RECONNECT", "Service UUID not found - invalid device")
            BleManager.getInstance().disconnect(bleDevice)
            scheduleNextAttempt()
            return
        }

        val writeChar = connectedService.characteristics.find { it.uuid == connectedBleUUID.writeUUID }
        val notifyChar = connectedService.characteristics.find { it.uuid == connectedBleUUID.notifyUUID }

        if (writeChar == null || notifyChar == null) {
            ProtocolLogger.log("RECONNECT", "Characteristics not found - write=${writeChar != null}, notify=${notifyChar != null}")
            BleManager.getInstance().disconnect(bleDevice)
            scheduleNextAttempt()
            return
        }

        ProtocolLogger.log("RECONNECT", "Device validated. Setting MTU to $MTU_SIZE...")

        BleManager.getInstance().setMtu(bleDevice, MTU_SIZE, object : BleMtuChangedCallback() {
            override fun onSetMTUFailure(exception: BleException) {
                ProtocolLogger.log("RECONNECT", "MTU setup FAILED: ${exception.description}")
                BleManager.getInstance().disconnect(bleDevice)
                scheduleNextAttempt()
            }

            override fun onMtuChanged(mtu: Int) {
                ProtocolLogger.log("RECONNECT", "MTU set to $mtu. Auto-reconnect SUCCESS!")
                onReconnectSuccess(bleDevice, connectedBleUUID)
            }
        })
    }

    private fun onReconnectSuccess(bleDevice: BleDevice, uuid: ZetaraBleUUID?) {
        stopReconnectLoop()
        onDeviceConnected(bleDevice)

        handler.postDelayed({
            ProtocolLogger.log("RECONNECT", "Notifying app of reconnection (after ${POST_RECONNECT_DELAY_MS}ms delay)")
            onReconnected?.invoke(bleDevice, uuid)
        }, POST_RECONNECT_DELAY_MS)
    }

    // ==================== Helpers ====================

    fun getSavedMac(): String? = prefs?.getString(KEY_LAST_MAC, null)

    private fun getSavedDeviceName(): String? = prefs?.getString(KEY_LAST_DEVICE_NAME, null)

    fun hasSavedDevice(): Boolean = getSavedMac() != null

    fun clearSavedDevice() {
        prefs?.edit()?.remove(KEY_LAST_MAC)?.remove(KEY_LAST_DEVICE_NAME)?.apply()
        ProtocolLogger.log("RECONNECT", "Saved device cleared")
    }

    /**
     * Call from Activity.onDestroy() to clean up handlers.
     */
    fun destroy() {
        stopReconnectLoop()
        stopHealthMonitor()
        handler.removeCallbacksAndMessages(null)
    }
}
