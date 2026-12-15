package com.nvarya.privacycontrol

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.drawable.Icon
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlin.random.Random

/**
 * Writes a fixed coordinate (plus a few metres of jitter) into the GPS and
 * network test providers once per second.
 *
 * Requires this app to be selected under Developer options > "Select mock
 * location app"; otherwise addTestProvider() throws SecurityException.
 */
class MockLocationService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var lm: LocationManager
    private var lat = 0.0
    private var lon = 0.0

    private val tick = object : Runnable {
        override fun run() {
            if (pushLocation()) handler.postDelayed(this, UPDATE_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        lm = getSystemService(LocationManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            lastError = null
            stopMock()
            return START_NOT_STICKY
        }

        val newLat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
        val newLon = intent.getDoubleExtra(EXTRA_LON, Double.NaN)
        val newLabel = intent.getStringExtra(EXTRA_LABEL) ?: ""
        // startForegroundService() requires startForeground() even if we stop right after.
        enterForeground(newLabel)

        if (newLat.isNaN() || newLon.isNaN() ||
            newLat !in -90.0..90.0 || newLon !in -180.0..180.0
        ) {
            lastError = "Invalid coordinates"
            stopMock()
            return START_NOT_STICKY
        }

        try {
            installProviders()
        } catch (e: SecurityException) {
            Log.w(TAG, "addTestProvider rejected", e)
            lastError = "Not selected as mock location app (Developer options)"
            stopMock()
            return START_NOT_STICKY
        }

        lat = newLat
        lon = newLon
        label = newLabel
        lastError = null
        isActive = true
        handler.removeCallbacks(tick)
        handler.post(tick)
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION") // legacy overload works on all API levels; ProviderProperties needs API 31
    private fun installProviders() {
        for (p in PROVIDERS) {
            try { lm.removeTestProvider(p) } catch (_: Exception) {}
            lm.addTestProvider(
                p, false, false, false, false, true, true, true,
                Criteria.POWER_LOW, Criteria.ACCURACY_FINE
            )
            lm.setTestProviderEnabled(p, true)
        }
    }

    private fun removeProviders() {
        for (p in PROVIDERS) {
            try { lm.removeTestProvider(p) } catch (_: Exception) {}
        }
    }

    /** Returns false if mocking had to stop. */
    private fun pushLocation(): Boolean {
        val la = lat + jitter()
        val lo = lon + jitter()
        try {
            for (p in PROVIDERS) {
                val loc = Location(p)
                loc.latitude = la
                loc.longitude = lo
                loc.accuracy = ACCURACY_M
                loc.time = System.currentTimeMillis()
                loc.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                lm.setTestProviderLocation(p, loc)
            }
            return true
        } catch (e: SecurityException) {
            Log.w(TAG, "mock permission revoked", e)
            lastError = "Mock location permission was revoked"
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "test provider missing", e)
            lastError = "Mock provider was removed"
        }
        stopMock()
        return false
    }

    private fun jitter() = (Random.nextDouble() - 0.5) * 2 * JITTER_DEG

    private fun enterForeground(text: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Mock location", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, LocationActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 2,
            Intent(this, MockLocationService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopAction = Notification.Action.Builder(
            Icon.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
            "Stop",
            stop
        ).build()
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Mock location active")
            .setContentText(text)
            .setContentIntent(open)
            .addAction(stopAction)
            .setOngoing(true)
            .build()
        try {
            startForeground(NOTIF_ID, notification)
        } catch (e: RuntimeException) {
            Log.w(TAG, "startForeground rejected", e)
        }
    }

    private fun stopMock() {
        handler.removeCallbacks(tick)
        removeProviders()
        isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        removeProviders()
        isActive = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.nvarya.privacycontrol.MOCK_STOP"
        const val EXTRA_LAT = "lat"
        const val EXTRA_LON = "lon"
        const val EXTRA_LABEL = "label"

        private const val TAG = "MockLocationService"
        private const val CHANNEL_ID = "mock_location"
        private const val NOTIF_ID = 2
        private const val UPDATE_MS = 1000L
        private const val ACCURACY_M = 5f
        private const val JITTER_DEG = 0.00003   // about 3 m
        private val PROVIDERS = arrayOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)

        @Volatile
        var isActive = false
            private set

        @Volatile
        var label = ""
            private set

        @Volatile
        var lastError: String? = null
            private set
    }
}
