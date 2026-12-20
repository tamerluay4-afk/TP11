package com.example.tp11

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

class ChatActivity : AppCompatActivity() {

    private lateinit var etHost: EditText
    private lateinit var etPort: EditText
    private lateinit var etNick: EditText
    private lateinit var etMessage: EditText
    private lateinit var btnConnect: Button
    private lateinit var btnSend: Button
    private lateinit var tvMessages: TextView
    private lateinit var scroll: ScrollView

    private val sendExecutor = Executors.newSingleThreadExecutor()
    @Volatile private var socket: Socket? = null
    @Volatile private var writer: PrintWriter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        etHost = findViewById(R.id.etHost)
        etPort = findViewById(R.id.etPort)
        etNick = findViewById(R.id.etNick)
        etMessage = findViewById(R.id.etMessage)
        btnConnect = findViewById(R.id.btnConnect)
        btnSend = findViewById(R.id.btnSend)
        tvMessages = findViewById(R.id.tvMessages)
        scroll = findViewById(R.id.scroll)

        btnConnect.setOnClickListener {
            if (socket == null) connect() else disconnect()
        }
        btnSend.setOnClickListener { send() }
    }

    private fun connect() {
        val host = etHost.text.toString().trim()
        val port = etPort.text.toString().toIntOrNull()
        val nick = etNick.text.toString().trim().ifEmpty { "Phone" }
        if (host.isEmpty() || port == null) {
            append("[Enter a valid server IP and port]")
            return
        }
        btnConnect.isEnabled = false
        append("[Connecting to $host:$port ...]")

        // Reader thread: connects, then loops on incoming lines (never on the main thread)
        Thread {
            var s: Socket? = null
            try {
                s = Socket()
                s.connect(InetSocketAddress(host, port), 5000)
                socket = s
                val w = PrintWriter(OutputStreamWriter(s.getOutputStream(), Charsets.UTF_8), true)
                writer = w
                w.println(nick)
                runOnUiThread { setConnected(true) }

                val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
                while (true) {
                    val line = reader.readLine() ?: break
                    runOnUiThread { append(line) }
                }
            } catch (e: Exception) {
                runOnUiThread { append("[Error] ${e.message}") }
            } finally {
                try { s?.close() } catch (_: Exception) {}
                socket = null
                writer = null
                runOnUiThread {
                    setConnected(false)
                    append("[Disconnected]")
                }
            }
        }.start()
    }

    private fun disconnect() {
        val s = socket
        sendExecutor.execute { try { s?.close() } catch (_: Exception) {} }
    }

    private fun send() {
        val msg = etMessage.text.toString().trim()
        if (msg.isEmpty()) return
        etMessage.text.clear()
        sendExecutor.execute { writer?.println(msg) }
    }

    private fun setConnected(connected: Boolean) {
        btnConnect.isEnabled = true
        btnConnect.text = if (connected) "Disconnect" else "Connect"
        btnSend.isEnabled = connected
        etMessage.isEnabled = connected
        etHost.isEnabled = !connected
        etPort.isEnabled = !connected
        etNick.isEnabled = !connected
    }

    private fun append(line: String) {
        tvMessages.append(line + "\n")
        scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
    }

    override fun onDestroy() {
        super.onDestroy()
        disconnect()
        sendExecutor.shutdown()
    }
}
