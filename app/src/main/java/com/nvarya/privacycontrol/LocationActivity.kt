package com.nvarya.privacycontrol

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

class LocationActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var status: TextView
    private lateinit var latInput: EditText
    private lateinit var lonInput: EditText

    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, REFRESH_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val title = TextView(this).apply {
            text = "Fake location"
            textSize = 24f
        }
        status = TextView(this).apply { textSize = 16f }
        val hint = TextView(this).apply {
            text = "Requires PrivacyControl to be selected under Developer options > " +
                "Select mock location app."
            textSize = 13f
        }
        latInput = coordinateField("Latitude (-90 to 90)")
        lonInput = coordinateField("Longitude (-180 to 180)")

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(status)
            addView(hint)
            addView(latInput)
            addView(lonInput)
            addView(button("Set this location") { startManual() })
            addView(button("Random city") { startRandom() })
            addView(button("Use real location") { stopMock() })
            addView(button("Open developer settings") { openDeveloperSettings() })
        }

        val root = ScrollView(this).apply {
            clipToPadding = false
            addView(column)
            padForSystemBars((16 * resources.displayMetrics.density).toInt())
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun render() {
        val error = MockLocationService.lastError
        status.text = when {
            MockLocationService.isActive -> "Mocking: ${MockLocationService.label}"
            error != null -> "Error: $error"
            else -> "Using real location"
        }
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    private fun coordinateField(hintText: String) = EditText(this).apply {
        hint = hintText
        inputType = InputType.TYPE_CLASS_NUMBER or
            InputType.TYPE_NUMBER_FLAG_DECIMAL or
            InputType.TYPE_NUMBER_FLAG_SIGNED
    }

    private fun parse(field: EditText) =
        field.text.toString().trim().replace(',', '.').toDoubleOrNull()

    private fun startManual() {
        val lat = parse(latInput)
        val lon = parse(lonInput)
        if (lat == null || lon == null || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            Toast.makeText(this, "Enter a valid latitude and longitude", Toast.LENGTH_SHORT).show()
            return
        }
        start(lat, lon, "Custom")
    }

    private fun startRandom() {
        val city = Cities.random()
        start(city.lat, city.lon, city.name)
    }

    private fun start(lat: Double, lon: Double, name: String) {
        val label = String.format(Locale.US, "%s (%.4f, %.4f)", name, lat, lon)
        startForegroundService(
            Intent(this, MockLocationService::class.java)
                .putExtra(MockLocationService.EXTRA_LAT, lat)
                .putExtra(MockLocationService.EXTRA_LON, lon)
                .putExtra(MockLocationService.EXTRA_LABEL, label)
        )
    }

    private fun stopMock() {
        startService(
            Intent(this, MockLocationService::class.java)
                .setAction(MockLocationService.ACTION_STOP)
        )
    }

    private fun openDeveloperSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (e: Exception) {
            Toast.makeText(
                this, "Open Settings > Developer options manually", Toast.LENGTH_LONG
            ).show()
        }
    }

    companion object {
        private const val REFRESH_MS = 1000L
    }
}
