package org.example

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class CellInfoActivity : AppCompatActivity() {

    lateinit var tvInfo: TextView
    lateinit var btnStart: Button
    lateinit var btnStop: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cell_info)

        tvInfo = findViewById(R.id.tvCellInfo)
        btnStart = findViewById(R.id.btnStart)
        btnStop = findViewById(R.id.btnStop)

        btnStart.setOnClickListener {
            val intent = Intent(this, LocationService::class.java)
            startForegroundService(intent)
            tvInfo.text = "Service started. Data is being collected..."
        }

        btnStop.setOnClickListener {
            val intent = Intent(this, LocationService::class.java)
            stopService(intent)
            tvInfo.text = "Service stopped."
        }
    }
}