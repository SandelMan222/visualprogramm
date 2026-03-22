package org.example

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.zeromq.ZContext
import org.zeromq.ZMQ

class NetworkActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_network)

        val textResult = findViewById<TextView>(R.id.textResult)
        val btnSend = findViewById<Button>(R.id.btnSend)

        btnSend.setOnClickListener {
            Thread {
                try {
                    ZContext().use { context ->
                        val socket = context.createSocket(ZMQ.REQ)
                        socket.connect("tcp://ВАШ_IP:5555")

                        socket.send("Hello from Android!")
                        val reply = socket.recvStr()

                        runOnUiThread {
                            textResult.text = "Server reply: $reply"
                        }
                    }
                } catch (e: Exception) {
                    runOnUiThread {
                        textResult.text = "Error: ${e.message}"
                    }
                }
            }.start()
        }
    }
}