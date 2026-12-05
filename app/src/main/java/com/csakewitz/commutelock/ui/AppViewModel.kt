package com.csakewitz.commutelock.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.csakewitz.commutelock.data.SavedRoute
import com.csakewitz.commutelock.data.Settings
import com.csakewitz.commutelock.data.Store
import com.csakewitz.commutelock.data.TravelEstimate
import com.csakewitz.commutelock.net.AppSignature
import com.csakewitz.commutelock.net.RoutesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class EstimateState(
    val loading: Boolean = false,
    val estimate: TravelEstimate? = null,
    val error: String? = null,
)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    private val _routes = MutableStateFlow(store.loadRoutes())
    val routes: StateFlow<List<SavedRoute>> = _routes.asStateFlow()

    private val _settings = MutableStateFlow(store.loadSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    /** Before noon we assume the trip to work. */
    private val _toWork = MutableStateFlow(Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12)
    val toWork: StateFlow<Boolean> = _toWork.asStateFlow()

    /** Keyed by [estimateKey]. */
    private val _estimates = MutableStateFlow<Map<String, EstimateState>>(emptyMap())
    val estimates: StateFlow<Map<String, EstimateState>> = _estimates.asStateFlow()

    fun setDirection(toWork: Boolean) {
        _toWork.value = toWork
        if (_routes.value.any { _estimates.value[estimateKey(it.id, toWork)]?.estimate == null }) refreshAll()
    }

    fun refreshAll() {
        val key = _settings.value.apiKey
        if (key.isBlank()) return
        val dir = _toWork.value
        _routes.value.forEach { route -> refresh(route, dir, key) }
    }

    private fun refresh(route: SavedRoute, toWork: Boolean, apiKey: String) {
        val k = estimateKey(route.id, toWork)
        _estimates.update { it + (k to (it[k] ?: EstimateState()).copy(loading = true, error = null)) }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val t = route.forDirection(toWork)
                    val pts = RoutesApi.normalize(listOf(t.origin) + t.waypoints + listOf(t.destination))
                    AppSignature.routesApi(getApplication(), apiKey)
                        .computeTravelTime(pts.first(), pts.last(), pts.subList(1, pts.size - 1))
                }
            }
            _estimates.update {
                it + (k to EstimateState(
                    loading = false,
                    estimate = result.getOrNull() ?: it[k]?.estimate,
                    error = result.exceptionOrNull()?.message,
                ))
            }
        }
    }

    fun saveRoute(route: SavedRoute) {
        val list = _routes.value.filter { it.id != route.id } + route
        _routes.value = list.sortedBy { it.letter }
        store.saveRoutes(_routes.value)
        _estimates.update { m -> m.filterKeys { !it.startsWith(route.id + ":") } }
        _settings.value.apiKey.takeIf { it.isNotBlank() }?.let { refresh(route, _toWork.value, it) }
    }

    fun deleteRoute(id: String) {
        _routes.value = _routes.value.filter { it.id != id }
        store.saveRoutes(_routes.value)
    }

    fun saveSettings(s: Settings) {
        val keyChanged = s.apiKey.trim() != _settings.value.apiKey
        _settings.value = s.copy(apiKey = s.apiKey.trim())
        store.saveSettings(_settings.value)
        if (keyChanged) {
            _estimates.value = emptyMap()
            refreshAll()
        }
    }

    companion object {
        fun estimateKey(routeId: String, toWork: Boolean) = "$routeId:$toWork"
    }
}
