package com.example.tp11

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.ScanResult
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.net.Inet4Address

class MainActivity : AppCompatActivity() {

    private lateinit var wifiManager: WifiManager
    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var tvStatus: TextView
    private lateinit var tvInfo: TextView
    private lateinit var adapter: ArrayAdapter<String>

    private val networks = mutableListOf<ScanResult>()
    private val rows = mutableListOf<String>()
    private var receiverRegistered = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var pendingAction: (() -> Unit)? = null

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            showResults()
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            if (hasPermissions()) {
                pendingAction?.invoke()
            } else {
                tvStatus.text = "Permission denied: Wi-Fi scanning is impossible."
                Toast.makeText(this, "Permissions are required", Toast.LENGTH_LONG).show()
            }
            pendingAction = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        connectivityManager =
            getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        tvStatus = findViewById(R.id.tvStatus)
        tvInfo = findViewById(R.id.tvInfo)
        val lv = findViewById<ListView>(R.id.lvNetworks)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, rows)
        lv.adapter = adapter
        lv.setOnItemClickListener { _, _, position, _ -> onNetworkClicked(networks[position]) }

        findViewById<Button>(R.id.btnScan).setOnClickListener { ensurePermissions { startScan() } }
        findViewById<Button>(R.id.btnCurrent).setOnClickListener {
            ensurePermissions { showCurrentConnection() }
        }
        findViewById<Button>(R.id.btnChat).setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java))
        }
    }

    // ---------- Permissions ----------

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun hasPermissions() = requiredPermissions().all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun ensurePermissions(action: () -> Unit) {
        if (hasPermissions()) {
            action()
            return
        }
        pendingAction = action
        AlertDialog.Builder(this)
            .setTitle("Permissions needed")
            .setMessage(
                "Android requires the Location" +
                    (if (Build.VERSION.SDK_INT >= 33) " and Nearby devices" else "") +
                    " permission to scan Wi-Fi networks and read their names. " +
                    "This application does not track your position."
            )
            .setPositiveButton("Continue") { _, _ ->
                permissionLauncher.launch(requiredPermissions())
            }
            .setNegativeButton("Cancel") { _, _ -> pendingAction = null }
            .show()
    }

    // ---------- Scan ----------

    private fun startScan() {
        if (!wifiManager.isWifiEnabled) {
            tvStatus.text = "Wi-Fi is off. Turn it on, then scan again."
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            return
        }
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                this, scanReceiver,
                IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }
        @Suppress("DEPRECATION")
        val started = wifiManager.startScan()
        if (started) {
            tvStatus.text = "Scanning..."
        } else {
            tvStatus.text = "Scan throttled by Android. Showing the last results."
            showResults()
        }
    }

    @SuppressLint("MissingPermission")
    private fun showResults() {
        val results = try {
            wifiManager.scanResults
        } catch (e: SecurityException) {
            tvStatus.text = "Permission missing."
            return
        }
        networks.clear()
        networks.addAll(
            results.filter { it.SSID.isNotBlank() }
                .distinctBy { it.SSID }
                .sortedByDescending { it.level }
        )
        rows.clear()
        networks.forEach {
            rows.add("${it.SSID}\nSignal: ${it.level} dBm (${signalLevel(it.level)}/4)  |  ${securityOf(it)}")
        }
        adapter.notifyDataSetChanged()
        tvStatus.text = "${networks.size} network(s) found. Tap one to connect."
    }

    @Suppress("DEPRECATION")
    private fun signalLevel(rssi: Int) = WifiManager.calculateSignalLevel(rssi, 5)

    private fun securityOf(r: ScanResult): String {
        val c = r.capabilities
        return when {
            c.contains("SAE") -> "WPA3"
            c.contains("WPA2") -> "WPA2"
            c.contains("WPA") -> "WPA"
            c.contains("WEP") -> "WEP"
            else -> "Open"
        }
    }

    // ---------- Connect ----------

    private fun onNetworkClicked(r: ScanResult) {
        when (securityOf(r)) {
            "Open" -> connectTo(r, null)
            "WEP" -> Toast.makeText(this, "WEP is not supported by Android 10+", Toast.LENGTH_LONG).show()
            else -> askPassword(r)
        }
    }

    private fun askPassword(r: ScanResult) {
        val input = EditText(this).apply {
            hint = "Password"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        AlertDialog.Builder(this)
            .setTitle("Connect to ${r.SSID}")
            .setView(input)
            .setPositiveButton("Connect") { _, _ -> connectTo(r, input.text.toString()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun connectTo(r: ScanResult, password: String?) {
        val builder = WifiNetworkSpecifier.Builder().setSsid(r.SSID)
        if (password != null) {
            val c = r.capabilities
            if (c.contains("SAE") && !c.contains("PSK")) builder.setWpa3Passphrase(password)
            else builder.setWpa2Passphrase(password)
        }
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .setNetworkSpecifier(builder.build())
            .build()

        releaseNetwork()
        val ssid = r.SSID
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                connectivityManager.bindProcessToNetwork(network)
                runOnUiThread { tvStatus.text = "Connected to $ssid" }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val info = caps.transportInfo as? WifiInfo
                val lp = connectivityManager.getLinkProperties(network)
                runOnUiThread { showInfo(ssid, info, lp) }
            }

            override fun onUnavailable() {
                runOnUiThread { tvStatus.text = "Connection failed or cancelled." }
            }

            override fun onLost(network: Network) {
                connectivityManager.bindProcessToNetwork(null)
                runOnUiThread { tvStatus.text = "Connection to $ssid lost." }
            }
        }
        networkCallback = cb
        tvStatus.text = "Connecting to $ssid ..."
        connectivityManager.requestNetwork(request, cb, 30_000)
    }

    private fun releaseNetwork() {
        networkCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {
            }
        }
        networkCallback = null
        connectivityManager.bindProcessToNetwork(null)
    }

    // ---------- Connection parameters ----------

    private fun showInfo(ssid: String, info: WifiInfo?, lp: LinkProperties?) {
        val ip = lp?.linkAddresses?.map { it.address }
            ?.firstOrNull { it is Inet4Address }?.hostAddress ?: "N/A"
        val rssi = info?.rssi?.let { "$it dBm" } ?: "N/A"
        val speed = info?.linkSpeed?.takeIf { it > 0 }?.let { "$it Mbps" } ?: "N/A"
        tvInfo.text = "SSID: $ssid\nIP address: $ip\nSignal strength: $rssi\nLink speed: $speed"
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun showCurrentConnection() {
        val info = wifiManager.connectionInfo
        if (info == null || info.networkId == -1) {
            tvInfo.text = "Not connected to any Wi-Fi network."
            return
        }
        val ip = info.ipAddress
        val ipStr = "${ip and 0xff}.${ip shr 8 and 0xff}.${ip shr 16 and 0xff}.${ip shr 24 and 0xff}"
        tvInfo.text = "SSID: ${info.ssid.trim('"')}\nIP address: $ipStr\n" +
            "Signal strength: ${info.rssi} dBm\nLink speed: ${info.linkSpeed} Mbps"
    }

    override fun onDestroy() {
        super.onDestroy()
        if (receiverRegistered) unregisterReceiver(scanReceiver)
        releaseNetwork()
    }
}
