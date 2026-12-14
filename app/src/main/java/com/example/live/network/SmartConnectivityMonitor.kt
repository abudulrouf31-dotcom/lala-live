package com.example.live.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class NetworkTransportType(val label: String) {
    WIFI("Wi-Fi"),
    CELLULAR("Mobile Data"),
    ETHERNET("Ethernet"),
    VPN("VPN"),
    NONE("Offline")
}

data class ConnectivityUiState(
    val isConnected: Boolean = true,
    val transport: NetworkTransportType = NetworkTransportType.WIFI,
    val wasDisconnected: Boolean = false,
    val disconnectedAtMillis: Long? = null,
    val lastReconnectedAtMillis: Long? = null,
    val lastTransportSwitchAtMillis: Long? = null,
    val reconnectingLiveSession: Boolean = false
)

/**
 * Real-time Android `ConnectivityManager.NetworkCallback` monitor for LALA LIVE.
 *
 * - Immediately detects internet loss and recovery with zero background polling overhead.
 * - Distinguishes Wi-Fi, Mobile Data, Ethernet, VPN, and Offline states.
 * - Triggers an instant callback when connectivity returns so active live sessions recover
 *   seamlessly without creating duplicate rooms.
 */
class SmartConnectivityMonitor(
    context: Context,
    private val onConnectionRestored: () -> Unit = {},
    private val onConnectionLost: () -> Unit = {},
    private val onTransportChanged: (from: NetworkTransportType, to: NetworkTransportType) -> Unit = { _, _ -> },
    private val onBriefBlipRecovered: () -> Unit = {}
) {
    companion object {
        private const val TAG = "SmartConnectivity"
    }

    private val appContext = context.applicationContext
    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _state = MutableStateFlow(readCurrentSnapshot())
    val state: StateFlow<ConnectivityUiState> = _state.asStateFlow()

    private var registered = false

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handleStateChange(readCurrentSnapshot(forceConnectedIfNetwork = network))
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val validated = hasUsableInternet(networkCapabilities)
            val transport = resolveTransport(networkCapabilities)
            handleStateChange(
                ConnectivityUiState(
                    isConnected = validated,
                    transport = if (validated) transport else NetworkTransportType.NONE
                )
            )
        }

        override fun onLost(network: Network) {
            // Re-query active network in case another interface (e.g. Wi-Fi -> 5G handoff) is already active
            handleStateChange(readCurrentSnapshot())
        }

        override fun onUnavailable() {
            handleStateChange(
                ConnectivityUiState(
                    isConnected = false,
                    transport = NetworkTransportType.NONE
                )
            )
        }
    }

    fun start() {
        if (registered) return
        val cm = connectivityManager ?: return
        runCatching {
            cm.registerDefaultNetworkCallback(networkCallback)
            registered = true
            handleStateChange(readCurrentSnapshot())
        }.onFailure { err ->
            Log.w(TAG, "Unable to register NetworkCallback: ${err.message}")
        }
    }

    fun refreshNow(): Boolean {
        val snap = readCurrentSnapshot()
        handleStateChange(snap)
        return snap.isConnected
    }

    fun setReconnectingLiveSession(reconnecting: Boolean) {
        _state.update { it.copy(reconnectingLiveSession = reconnecting) }
    }

    fun clearRestoredNotice() {
        _state.update { it.copy(wasDisconnected = false) }
    }

    fun stop() {
        if (!registered) return
        val cm = connectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(networkCallback) }
        registered = false
    }

    private fun handleStateChange(snapshot: ConnectivityUiState) {
        val prev = _state.value
        val now = System.currentTimeMillis()
        val wasTrulyOffline = !prev.isConnected &&
            prev.disconnectedAtMillis != null &&
            (now - prev.disconnectedAtMillis) >= 2_500L
        val transitionedOfflineToOnline = !prev.isConnected && snapshot.isConnected
        val transitionedOnlineToOffline = prev.isConnected && !snapshot.isConnected
        val transportSwitched = prev.isConnected && snapshot.isConnected &&
            prev.transport != snapshot.transport &&
            prev.transport != NetworkTransportType.NONE &&
            snapshot.transport != NetworkTransportType.NONE

        _state.value = prev.copy(
            isConnected = snapshot.isConnected,
            transport = snapshot.transport,
            wasDisconnected = when {
                transitionedOfflineToOnline && wasTrulyOffline -> true
                !snapshot.isConnected -> false
                else -> prev.wasDisconnected
            },
            disconnectedAtMillis = when {
                transitionedOnlineToOffline -> now
                snapshot.isConnected -> null
                else -> prev.disconnectedAtMillis
            },
            lastReconnectedAtMillis = if (transitionedOfflineToOnline) now else prev.lastReconnectedAtMillis,
            lastTransportSwitchAtMillis = if (transportSwitched) now else prev.lastTransportSwitchAtMillis,
            reconnectingLiveSession = if (!snapshot.isConnected) false else prev.reconnectingLiveSession
        )

        if (transitionedOnlineToOffline) {
            onConnectionLost()
        } else if (transitionedOfflineToOnline) {
            if (wasTrulyOffline) {
                onConnectionRestored()
            } else {
                // Brief <2.5s drop: silently verify/recover active live streams without flashing global banner
                onBriefBlipRecovered()
            }
        } else if (transportSwitched) {
            onTransportChanged(prev.transport, snapshot.transport)
        }
    }

    private fun readCurrentSnapshot(forceConnectedIfNetwork: Network? = null): ConnectivityUiState {
        val cm = connectivityManager ?: return ConnectivityUiState(isConnected = true)
        return runCatching {
            val activeNet = cm.activeNetwork ?: forceConnectedIfNetwork
            val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
            if (caps == null) {
                ConnectivityUiState(isConnected = false, transport = NetworkTransportType.NONE)
            } else {
                val connected = hasUsableInternet(caps)
                ConnectivityUiState(
                    isConnected = connected,
                    transport = if (connected) resolveTransport(caps) else NetworkTransportType.NONE
                )
            }
        }.getOrElse {
            ConnectivityUiState(isConnected = true, transport = NetworkTransportType.WIFI)
        }
    }

    private fun hasUsableInternet(caps: NetworkCapabilities): Boolean {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val notSuspended = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
        } else {
            true
        }
        val hasKnownTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return hasInternet && notSuspended && hasKnownTransport
    }

    private fun resolveTransport(caps: NetworkCapabilities): NetworkTransportType = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportType.WIFI
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportType.CELLULAR
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportType.ETHERNET
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransportType.VPN
        else -> NetworkTransportType.NONE
    }
}
