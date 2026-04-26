package org.example

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.annotation.SuppressLint
import android.os.Bundle
import android.os.IBinder
import android.telephony.*
import androidx.core.app.NotificationCompat
import org.zeromq.ZContext
import org.zeromq.ZMQ
import java.text.SimpleDateFormat
import java.util.*

class LocationService : Service() {

    private lateinit var locationManager: LocationManager
    private lateinit var telephonyManager: TelephonyManager

    @Volatile private var running = false
    @Volatile private var lastLocation: Location? = null
    @Volatile private var lastJson: String = "{}"

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, createNotification())
        running = true
        startGps()
        startCellCollector()
        startSenderThread()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        running = false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotification(): Notification {
        val channelId = "location_service"
        val channel = NotificationChannel(channelId, "Location Service", NotificationManager.IMPORTANCE_LOW)
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Cell Info")
            .setContentText("Collecting data...")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .build()
    }

    @SuppressLint("MissingPermission")
    private fun startGps() {
        val last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        if (last != null) lastLocation = last
        locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0f,
            object : LocationListener {
                override fun onLocationChanged(loc: Location) { lastLocation = loc }
                override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
            })
    }

    @SuppressLint("MissingPermission")
    private fun startCellCollector() {
        Thread {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            while (running) {
                val loc = lastLocation
                val cellInfoList = telephonyManager.allCellInfo ?: emptyList()

                val lteList = mutableListOf<Map<String, Any>>()
                val gsmList = mutableListOf<Map<String, Any>>()
                val nrList = mutableListOf<Map<String, Any>>()

                for (cell in cellInfoList) {
                    when (cell) {
                        is CellInfoLte -> {
                            val id = cell.cellIdentity
                            val sig = cell.cellSignalStrength
                            lteList.add(mapOf(
                                "band" to (id.bands.firstOrNull() ?: 0),
                                "cid" to id.ci,
                                "earfcn" to id.earfcn,
                                "mcc" to (id.mccString ?: ""),
                                "mnc" to (id.mncString ?: ""),
                                "pci" to id.pci,
                                "tac" to id.tac,
                                "asu" to sig.asuLevel,
                                "cqi" to sig.cqi,
                                "rsrp" to sig.rsrp,
                                "rsrq" to sig.rsrq,
                                "rssi" to sig.rssi,
                                "rssnr" to sig.rssnr,
                                "timing_advance" to sig.timingAdvance
                            ))
                        }
                        is CellInfoGsm -> {
                            val id = cell.cellIdentity
                            val sig = cell.cellSignalStrength
                            gsmList.add(mapOf(
                                "cid" to id.cid,
                                "bsic" to id.bsic,
                                "arfcn" to id.arfcn,
                                "lac" to id.lac,
                                "mcc" to (id.mccString ?: ""),
                                "mnc" to (id.mncString ?: ""),
                                "dbm" to sig.dbm,
                                "rssi" to sig.rssi,
                                "timing_advance" to sig.timingAdvance
                            ))
                        }
                        is CellInfoNr -> {
                            val id = cell.cellIdentity as CellIdentityNr
                            val sig = cell.cellSignalStrength as CellSignalStrengthNr
                            nrList.add(mapOf(
                                "band" to (id.bands.firstOrNull() ?: 0),
                                "nci" to id.nci,
                                "pci" to id.pci,
                                "nrarfcn" to id.nrarfcn,
                                "tac" to id.tac,
                                "mcc" to (id.mccString ?: ""),
                                "mnc" to (id.mncString ?: ""),
                                "ss_rsrp" to sig.ssRsrp,
                                "ss_rsrq" to sig.ssRsrq,
                                "ss_sinr" to sig.ssSinr,
                                "timing_advance" to sig.timingAdvanceMicros
                            ))
                        }
                    }
                }

                val locMap = if (loc != null) mapOf(
                    "latitude" to loc.latitude,
                    "longitude" to loc.longitude,
                    "altitude" to loc.altitude,
                    "timestamp" to sdf.format(Date()),
                    "accuracy" to loc.accuracy
                ) else mapOf()

                lastJson = buildJson(lteList, gsmList, nrList, locMap)
                saveToFile(lastJson)
                Thread.sleep(3000)
            }
        }.start()
    }

    private fun startSenderThread() {
        Thread {
            while (running) {
                try {
                    ZContext().use { ctx ->
                        val socket = ctx.createSocket(ZMQ.REQ)
                        socket.connect("tcp://192.168.0.12:5555")
                        while (running) {
                            socket.send(lastJson)
                            socket.recvStr()
                            Thread.sleep(3000)
                        }
                    }
                } catch (e: Exception) {
                    Thread.sleep(5000)
                }
            }
        }.start()
    }

    private fun saveToFile(json: String) {
        try {
            val file = java.io.File(getExternalFilesDir(null), "locations.json")
            val existing = if (file.exists()) file.readText() else "[]"
            val arr = org.json.JSONArray(existing)
            arr.put(org.json.JSONObject(json))
            file.writeText(arr.toString(4))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun buildJson(
        lte: List<Map<String, Any>>,
        gsm: List<Map<String, Any>>,
        nr: List<Map<String, Any>>,
        loc: Map<String, Any>
    ): String {
        fun valueToJson(v: Any): String = when (v) {
            is String -> "\"$v\""
            else -> v.toString()
        }
        fun mapToJson(m: Map<String, Any>): String =
            "{" + m.entries.joinToString(",") { "\"${it.key}\":${valueToJson(it.value)}" } + "}"
        fun listToJson(l: List<Map<String, Any>>): String =
            "[" + l.joinToString(",") { mapToJson(it) } + "]"
        return "{\"lte\":${listToJson(lte)},\"gsm\":${listToJson(gsm)},\"nr\":${listToJson(nr)},\"location\":${mapToJson(loc)}}"
    }
}