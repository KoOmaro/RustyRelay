package com.sujalx7.rustyrelay.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.sujalx7.rustyrelay.protocol.ProtocolConstants
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class DiscoveredServer(
    val name: String,
    val host: String,
    val controlPort: Int,
    val pinRequired: Boolean,
)

class MdnsBrowser(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val _servers = MutableStateFlow<List<DiscoveredServer>>(emptyList())
    val servers: StateFlow<List<DiscoveredServer>> = _servers

    private val _micReceivers = MutableStateFlow<List<DiscoveredServer>>(emptyList())
    val micReceivers: StateFlow<List<DiscoveredServer>> = _micReceivers

    private var active = false
    private val map = LinkedHashMap<String, DiscoveredServer>()
    private val micMap = LinkedHashMap<String, DiscoveredServer>()

    private val discoveryListener = object : NsdManager.DiscoveryListener {
        override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
            active = false
        }

        override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {
            active = false
        }

        override fun onDiscoveryStarted(serviceType: String?) {
            active = true
        }

        override fun onDiscoveryStopped(serviceType: String?) {
            active = false
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            if (serviceInfo.serviceType?.contains("_rustyrelay._udp") != true) return
            runCatching {
                nsd.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val attrs = resolved.attributes
                        val role = attrs["role"]?.let { String(it, Charsets.UTF_8) } ?: "sender"
                        val ctrlPort = attrs["ctrl"]
                            ?.let { String(it, Charsets.UTF_8).toIntOrNull() }
                            ?: ProtocolConstants.DEFAULT_CONTROL_PORT
                        val pinReq = attrs["pin"]
                            ?.let { String(it, Charsets.UTF_8) == "1" }
                            ?: false
                        val name = resolved.serviceName ?: "RustyRelay-PC"

                        // Collect every advertised IPv4 address so BOTH USB and Wi-Fi entries appear!
                        val ips = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            resolved.hostAddresses.mapNotNull { it.hostAddress }.filter { it.contains('.') }
                        } else {
                            listOfNotNull(resolved.host?.hostAddress).filter { it.contains('.') }
                        }
                        if (ips.isEmpty()) return

                        if (role == "receiver") {
                            synchronized(micMap) {
                                ips.forEach { ip ->
                                    micMap["$name@$ip"] = DiscoveredServer(name, ip, ctrlPort, false)
                                }
                                _micReceivers.value = micMap.values.toList()
                            }
                        } else {
                            synchronized(map) {
                                ips.forEach { ip ->
                                    map["$name@$ip"] = DiscoveredServer(name, ip, ctrlPort, pinReq)
                                }
                                _servers.value = map.values.toList()
                            }
                        }
                    }
                })
            }
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            val name = serviceInfo.serviceName ?: return
            synchronized(map) {
                map.keys.removeAll { it.startsWith("$name@") }
                _servers.value = map.values.toList()
            }
            synchronized(micMap) {
                micMap.keys.removeAll { it.startsWith("$name@") }
                _micReceivers.value = micMap.values.toList()
            }
        }
    }

    fun start() {
        if (active) return
        runCatching {
            nsd.discoverServices(ProtocolConstants.SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }
    }

    fun refresh() {
        stop()
        synchronized(map) {
            map.clear()
            _servers.value = emptyList()
        }
        synchronized(micMap) {
            micMap.clear()
            _micReceivers.value = emptyList()
        }
        // Delay briefly so Android NsdManager finishes stopping before starting a fresh scan.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            start()
        }, 250L)
    }

    /** Restarts discovery without clearing already-found PCs so cards never blink or vanish. */
    fun keepAliveScan() {
        if (!active) start()
    }

    fun stop() {
        if (!active) return
        runCatching {
            nsd.stopServiceDiscovery(discoveryListener)
        }
        active = false
    }
}
