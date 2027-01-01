package dev.cameronpak.muser1

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.PowerManager

/**
 * Keeps the wake word going behind a dark screen. Listening holds the processor awake, so unless the owner chose
 * "Always" it runs only on the charger; on battery this service holds nothing and the device sleeps.
 */
class WakeWordService : Service() {
    companion object {
        const val OFF = 0; const val CHARGING = 1; const val ALWAYS = 2
        fun mode(context: Context) = context.getSharedPreferences("gadget_ui", MODE_PRIVATE).getInt("wake_word", CHARGING)
        /** Start or stop to match the setting. Call with the app on screen: Android allows the microphone only then. */
        fun sync(context: Context) {
            val intent = Intent(context, WakeWordService::class.java)
            val wanted = mode(context) != OFF && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            runCatching { if (wanted) context.startForegroundService(intent) else context.stopService(intent) }
                .onFailure { android.util.Log.w("MuseR1", "wake word service", it) }
        }
    }
    private val word by lazy { WakeWord(this) { heard() } }
    private val lock by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "muser1:wakeword").apply { setReferenceCounted(false) } }
    private var powered = false
    private val battery = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { powered = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0; update() }
    }
    override fun onBind(intent: Intent?) = null
    override fun onCreate() {
        super.onCreate()
        registerReceiver(battery, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("wake-word", "Wake word", NotificationManager.IMPORTANCE_MIN))
        val note = Notification.Builder(this, "wake-word").setSmallIcon(R.drawable.ic_mic).setContentTitle("Wake word is on")
            .setContentIntent(PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build()
        // Refused when Android restarts the service by itself behind other apps; the next time Muse opens starts it again.
        try { startForeground(7302, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) }
        catch (error: Exception) { android.util.Log.w("MuseR1", "wake word service refused", error); stopSelf(); return START_NOT_STICKY }
        update()
        return START_STICKY
    }
    private fun update() {
        val listen = when (mode(this)) { ALWAYS -> true; CHARGING -> powered; else -> false }
        if (listen) { if (!lock.isHeld) lock.acquire(); word.start() } else { word.stop(); if (lock.isHeld) lock.release() }
    }
    @Suppress("DEPRECATION")
    private fun heard() {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP, "muser1:heard").acquire(5000)
        // The accessibility service may open the app from the background; an ordinary service may not.
        (SideButtonService.instance ?: this).startActivity(Intent(this, MainActivity::class.java).putExtra("wake_call", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
    override fun onDestroy() { unregisterReceiver(battery); word.stop(); if (lock.isHeld) lock.release(); super.onDestroy() }
}
