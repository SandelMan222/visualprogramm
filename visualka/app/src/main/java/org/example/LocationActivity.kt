package org.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import org.zeromq.ZContext
import org.zeromq.ZMQ
import java.text.SimpleDateFormat
import java.util.*

class LocationActivity : AppCompatActivity() {

    lateinit var tvDannye: TextView
    lateinit var manager: LocationManager

    @Volatile private var running = false
    @Volatile private var lastLocation: Location? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_location)

        tvDannye = findViewById(R.id.tvDannye)
        manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
        } else {
            startAll()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startAll()
        }
    }

    private fun startAll() {
        running = true
        startGps()
        startDisplayThread()
        startSenderThread()
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        val last = manager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        if (last != null) {
            lastLocation = last
        }

        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0f, object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                lastLocation = loc
            }
            override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
        })
    }

    private fun startDisplayThread() {
        Thread {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            while (running) {
                val loc = lastLocation
                val text = if (loc != null) {
                    "Широта: ${loc.latitude}\nДолгота: ${loc.longitude}\nВысота: ${loc.altitude}\nВремя: ${sdf.format(Date())}"
                } else {
                    "Ожидание GPS..."
                }
                runOnUiThread { tvDannye.text = text }
                Thread.sleep(2000)
            }
        }.start()
    }

    private fun startSenderThread() {
        Thread {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            while (running) {
                try {
                    ZContext().use { ctx ->
                        val socket = ctx.createSocket(ZMQ.REQ)
                        socket.connect("tcp://192.168.0.12:5555")
                        while (running) {
                            val loc = lastLocation
                            if (loc != null) {
                                val json = "{\"latitude\":${loc.latitude},\"longitude\":${loc.longitude},\"altitude\":${loc.altitude},\"timestamp\":\"${sdf.format(Date())}\"}"
                                socket.send(json)
                                socket.recvStr()
                            }
                            Thread.sleep(3000)
                        }
                    }
                } catch (e: Exception) {
                    Thread.sleep(5000)
                }
            }
        }.start()
    }

    override fun onDestroy() {
        super.onDestroy()
        running = false
    }
}