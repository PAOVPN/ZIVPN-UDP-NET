package com.example.vpn

import com.example.data.TunnelStats
import com.example.data.VpnConnectionState
import com.example.data.ZiVpnServerNode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object VpnRuntimeBus {
    private val _connectionState = MutableStateFlow(VpnConnectionState.DISCONNECTED)
    val connectionState: StateFlow<VpnConnectionState> = _connectionState.asStateFlow()

    private val _stats = MutableStateFlow(TunnelStats())
    val stats: StateFlow<TunnelStats> = _stats.asStateFlow()

    private val _activeServer = MutableStateFlow<ZiVpnServerNode?>(null)
    val activeServer: StateFlow<ZiVpnServerNode?> = _activeServer.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun updateState(state: VpnConnectionState, error: String? = null) {
        _connectionState.value = state
        _errorMessage.value = error
        if (state == VpnConnectionState.DISCONNECTED) {
            _stats.value = TunnelStats()
            _activeServer.value = null
        }
    }

    fun setActiveServer(node: ZiVpnServerNode?) {
        _activeServer.value = node
    }

    fun updateStats(stats: TunnelStats) {
        _stats.value = stats
    }

    fun appendLog(message: String) {
        val stamp = timeFormat.format(Date())
        val entry = "[$stamp] $message"
        val current = _logs.value
        _logs.value = (current + entry).takeLast(120)
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}
