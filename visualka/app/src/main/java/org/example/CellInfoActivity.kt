package org.example

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.telephony.*
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import org.zeromq.ZContext
import org.zeromq.ZMQ
import java.text.SimpleDateFormat
import java.util.*

class CellInfoActivity : AppCompatActivity() {

    lateinit var tvInfo: TextView
    lateinit var locationManager: LocationManager
    lateinit var telephonyManager: TelephonyManager

    @Volatile private var running = false
    @Volatile private var lastLocation: Location? = null
    @Volatile private var lastJson: String = "{}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cell_info)

        tvInfo = findViewById(R.id.tvCellInfo)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

        val permissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )

        if (permissions.all {
                ActivityCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
            }) {
            startAll()
        } else {
            ActivityCompat.requestPermissions(this, permissions, 100)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            startAll()
        }
    }

    private fun startAll() {
        running = true
        startGps()
        startCellCollector()
        startSenderThread()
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
                                "band" to id.bands.firstOrNull().toString(),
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
                                "band" to id.bands.firstOrNull().toString(),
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

                val json = buildJson(lteList, gsmList, nrList, locMap)
                lastJson = json

                val display = buildDisplay(lteList, gsmList, nrList, locMap)
                runOnUiThread { tvInfo.text = display }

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

    private fun buildJson(
        lte: List<Map<String, Any>>,
        gsm: List<Map<String, Any>>,
        nr: List<Map<String, Any>>,
        loc: Map<String, Any>
    ): String {
        fun mapToJson(m: Map<String, Any>): String =
            "{" + m.entries.joinToString(",") { "\"${it.key}\":\"${it.value}\"" } + "}"
        fun listToJson(l: List<Map<String, Any>>): String =
            "[" + l.joinToString(",") { mapToJson(it) } + "]"
        return "{\"lte\":${listToJson(lte)},\"gsm\":${listToJson(gsm)},\"nr\":${listToJson(nr)},\"location\":${mapToJson(loc)}}"
    }

    private fun buildDisplay(
        lte: List<Map<String, Any>>,
        gsm: List<Map<String, Any>>,
        nr: List<Map<String, Any>>,
        loc: Map<String, Any>
    ): String {
        val sb = StringBuilder()
        if (lte.isNotEmpty()) {
            sb.appendLine("=== LTE ===")
            lte.forEach { c -> c.forEach { sb.appendLine("${it.key}: ${it.value}") } }
        }
        if (gsm.isNotEmpty()) {
            sb.appendLine("=== GSM ===")
            gsm.forEach { c -> c.forEach { sb.appendLine("${it.key}: ${it.value}") } }
        }
        if (nr.isNotEmpty()) {
            sb.appendLine("=== NR (5G) ===")
            nr.forEach { c -> c.forEach { sb.appendLine("${it.key}: ${it.value}") } }
        }
        if (loc.isNotEmpty()) {
            sb.appendLine("=== Location ===")
            loc.forEach { sb.appendLine("${it.key}: ${it.value}") }
        }
        return sb.toString().ifEmpty { "Ожидание данных..." }
    }

    override fun onDestroy() {
        super.onDestroy()
        running = false
    }
}