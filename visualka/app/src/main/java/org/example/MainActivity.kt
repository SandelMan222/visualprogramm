package org.example

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val btnGoCalc = findViewById<Button>(R.id.btnGoCalc)
        val btnGoMusic = findViewById<Button>(R.id.btnGoMusic)
        val btnGoLocation = findViewById<Button>(R.id.btnGoLocation)
        val btnGoNetwork = findViewById<Button>(R.id.btnGoNetwork)

        btnGoCalc.setOnClickListener {
            startActivity(Intent(this, CalculatorActivity::class.java))
        }

        btnGoMusic.setOnClickListener {
            startActivity(Intent(this, MusicActivity::class.java))
        }

        btnGoLocation.setOnClickListener {
            startActivity(Intent(this, LocationActivity::class.java))
        }

        btnGoNetwork.setOnClickListener {
            startActivity(Intent(this, NetworkActivity::class.java))
        }
        val btnGoCellInfo = findViewById<Button>(R.id.btnGoCellInfo)

        btnGoCellInfo.setOnClickListener {
            startActivity(Intent(this, CellInfoActivity::class.java))
        }
    }
}