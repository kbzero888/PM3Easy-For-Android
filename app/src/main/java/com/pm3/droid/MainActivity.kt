package com.pm3.droid

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.pm3.droid.engine.Pm3Engine
import com.pm3.droid.ui.Pm3App
import com.pm3.droid.ui.theme.PM3DroidTheme
import com.pm3.droid.ui.theme.ThemeMode
import com.pm3.droid.util.PrefsManager

class MainActivity : ComponentActivity() {

    private lateinit var engine: Pm3Engine
    private lateinit var prefs: PrefsManager
    private val ACTION_USB_PERMISSION = "com.pm3.droid.USB_PERMISSION"

    private val storagePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        engine.refreshDumpFiles()
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    if (device != null) {
                        requestUsbPermissionIfNeeded(device)
                        engine.onUsbAttachedOrConnect()
                    }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    engine.onUsbDetached()
                }
                ACTION_USB_PERMISSION -> {
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                        engine.onUsbAttachedOrConnect()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = PrefsManager(this)
        engine = Pm3Engine(this).apply {
            onHapticFeedback = { triggerHaptic() }
        }

        updateKeepScreenOnFlag(prefs.keepScreenOn)

        registerUsbReceiver()
        checkAndRequestStoragePermissions()
        checkExistingUsbDevices()

        setContent {
            var themeMode by remember {
                mutableStateOf(
                    ThemeMode.entries.getOrElse(prefs.themeMode.value) { ThemeMode.SYSTEM }
                )
            }
            var keepScreenOn by remember { mutableStateOf(prefs.keepScreenOn) }

            PM3DroidTheme(themeMode = themeMode) {
                Pm3App(
                    engine = engine,
                    themeMode = themeMode,
                    onCycleTheme = {
                        val nextValues = ThemeMode.entries
                        val nextMode = nextValues[(themeMode.ordinal + 1) % nextValues.size]
                        themeMode = nextMode
                        prefs.themeMode = com.pm3.droid.util.ThemeMode.fromValue(nextMode.ordinal)
                    },
                    keepScreenOn = keepScreenOn,
                    onToggleKeepScreenOn = {
                        val nextKeep = !keepScreenOn
                        keepScreenOn = nextKeep
                        prefs.keepScreenOn = nextKeep
                        updateKeepScreenOnFlag(nextKeep)
                    }
                )
            }
        }
    }

    private fun updateKeepScreenOnFlag(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun registerUsbReceiver() {
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(ACTION_USB_PERMISSION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(usbReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(usbReceiver, filter)
        }
    }

    private fun checkExistingUsbDevices() {
        val usbManager = getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        val pm3Device = usbManager.deviceList.values.firstOrNull { device ->
            (device.vendorId == 0x9AC4 && device.productId == 0x4B8F) ||
                (device.vendorId == 0x2D2D && device.productId == 0x504D)
        }
        if (pm3Device != null) {
            requestUsbPermissionIfNeeded(pm3Device)
            engine.onUsbAttachedOrConnect()
        }
    }

    private fun requestUsbPermissionIfNeeded(device: UsbDevice) {
        val usbManager = getSystemService(Context.USB_SERVICE) as? UsbManager ?: return
        if (!usbManager.hasPermission(device)) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else {
                0
            }
            val pi = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION), flags)
            usbManager.requestPermission(device, pi)
        }
    }

    private fun checkAndRequestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (_: Exception) {
                }
            }
        } else {
            val perms = arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
            if (perms.any { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }) {
                storagePermLauncher.launch(perms)
            }
        }
    }

    private fun triggerHaptic() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v?.vibrate(45)
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            unregisterReceiver(usbReceiver)
        } catch (_: Exception) {
        }
        engine.destroy()
    }
}
