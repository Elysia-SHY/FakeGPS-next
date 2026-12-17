package com.mockrun.app.core.location

import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.MockSimulationMode
import com.mockrun.app.domain.model.SimulatedPoint
import com.mockrun.app.domain.model.SimulationState
import com.mockrun.app.domain.model.SimulationStatus
import com.mockrun.app.domain.model.WayPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton state holder shared between [MockLocationService] (writer)
 * and ViewModels (readers). This avoids the need for service binding.
 */
@Singleton
class SimulationStateRepository @Inject constructor() {

    private val _state = MutableStateFlow(SimulationState())
    val state: StateFlow<SimulationState> = _state.asStateFlow()

    val currentState: SimulationState get() = _state.value

    private val _activeMode = MutableStateFlow(MockSimulationMode.NONE)
    val activeMode: StateFlow<MockSimulationMode> = _activeMode.asStateFlow()

    // Independent Joystick Simulation State (decoupled from route simulation)
    private val _isJoystickActive = MutableStateFlow(false)
    val isJoystickActive: StateFlow<Boolean> = _isJoystickActive.asStateFlow()

    private val _joystickLocation = MutableStateFlow<WayPoint?>(null)
    val joystickLocation: StateFlow<WayPoint?> = _joystickLocation.asStateFlow()

    fun setJoystickActive(active: Boolean) {
        _isJoystickActive.value = active
        if (active) {
            clearRouteState()
            _activeMode.value = MockSimulationMode.JOYSTICK
        } else {
            _joystickLocation.value = null
            if (_activeMode.value == MockSimulationMode.JOYSTICK) {
                _activeMode.value = if (_isPointMockActive.value) {
                    MockSimulationMode.SINGLE_POINT
                } else {
                    MockSimulationMode.NONE
                }
            }
        }
    }

    fun updateJoystickLocation(latitude: Double, longitude: Double) {
        _joystickLocation.value = WayPoint(latitude, longitude)
    }

    // Single-Point Virtual Mock Location (单点定点驻留模拟)
    private val _isPointMockActive = MutableStateFlow(false)
    val isPointMockActive: StateFlow<Boolean> = _isPointMockActive.asStateFlow()

    private val _pointMockLocation = MutableStateFlow<WayPoint?>(null)
    val pointMockLocation: StateFlow<WayPoint?> = _pointMockLocation.asStateFlow()

    // Selected / Target Virtual Location (persisted across screens even when mock is not active)
    private val _selectedTargetLocation = MutableStateFlow<WayPoint?>(null)
    val selectedTargetLocation: StateFlow<WayPoint?> = _selectedTargetLocation.asStateFlow()

    // Real Device Physical Location (captured from hardware GPS/sensors)
    private val _realPhysicalLocation = MutableStateFlow<WayPoint?>(null)
    val realPhysicalLocation: StateFlow<WayPoint?> = _realPhysicalLocation.asStateFlow()

    fun updateSelectedTarget(latitude: Double, longitude: Double) {
        _selectedTargetLocation.value = WayPoint(latitude, longitude)
    }

    fun updateRealPhysicalLocation(latitude: Double, longitude: Double) {
        _realPhysicalLocation.value = WayPoint(latitude, longitude)
    }

    fun setPointMock(active: Boolean, location: WayPoint? = null) {
        if (active) {
            clearRouteState()
        }
        _isPointMockActive.value = active
        _pointMockLocation.value = if (active) location else null
        if (active && location != null) {
            _selectedTargetLocation.value = location
        }
        _activeMode.value = when {
            _isJoystickActive.value -> MockSimulationMode.JOYSTICK
            active -> MockSimulationMode.SINGLE_POINT
            _activeMode.value == MockSimulationMode.SINGLE_POINT -> MockSimulationMode.NONE
            else -> _activeMode.value
        }
    }

    // Pending Route for IPC-free simulation startup
    private var _pendingRoute: Route? = null
    val pendingRoute: Route? get() = _pendingRoute

    fun prepareRoute(route: Route) {
        _pendingRoute = route
    }

    fun onSimulationStarted(route: Route, speedKmh: Float) {
        _isPointMockActive.value = false
        _pointMockLocation.value = null
        _isJoystickActive.value = false
        _joystickLocation.value = null
        _pendingRoute = route
        _activeMode.value = MockSimulationMode.ROUTE
        _state.value = SimulationState(
            status = SimulationStatus.Running,
            route = route,
            speedKmh = speedKmh,
            startTimeMs = System.currentTimeMillis(),
            pausedElapsedMs = _state.value.pausedElapsedMs  // keep accumulated time on resume
        )
    }

    fun onLocationUpdate(point: SimulatedPoint) {
        _state.update { cur ->
            val runElapsed = cur.startTimeMs?.let { System.currentTimeMillis() - it } ?: 0L
            cur.copy(
                currentWayPoint = WayPoint(point.latitude, point.longitude, point.altitude),
                progressPercent = point.progressPercent,
                distanceTraveledMeters = point.distanceTraveled,
                elapsedTimeMs = cur.pausedElapsedMs + runElapsed,
                bearing = point.bearing,
                currentSpeedKmh = if (cur.status == SimulationStatus.Running) point.speed * 3.6f else 0f,
                lapIndex = point.lapIndex
            )
        }
    }

    fun onPaused(progressPercent: Float) {
        val cur = _state.value
        val runElapsed = cur.startTimeMs?.let { System.currentTimeMillis() - it } ?: 0L
        _state.value = cur.copy(
            status = SimulationStatus.Paused,
            currentSpeedKmh = 0f,
            progressPercent = progressPercent,
            pausedElapsedMs = cur.pausedElapsedMs + runElapsed,
            startTimeMs = null
        )
        _activeMode.value = MockSimulationMode.ROUTE
    }

    fun onSimulationCompleted() {
        _state.value = _state.value.copy(
            status = SimulationStatus.Completed,
            currentSpeedKmh = 0f,
            progressPercent = 1f
        )
        _activeMode.value = MockSimulationMode.NONE
    }

    fun onStopped() {
        _pendingRoute = null
        _state.value = SimulationState()   // full reset
        _activeMode.value = when {
            _isJoystickActive.value -> MockSimulationMode.JOYSTICK
            _isPointMockActive.value -> MockSimulationMode.SINGLE_POINT
            else -> MockSimulationMode.NONE
        }
    }

    fun onError(message: String) {
        _state.value = _state.value.copy(status = SimulationStatus.Error(message))
    }

    fun setSpeed(speedKmh: Float) {
        _state.update { it.copy(speedKmh = speedKmh) }
    }

    /**
     * Route state and single-point state can never coexist. This is intentionally synchronous so a
     * paused route cannot briefly survive while a point-mock foreground-service intent is starting.
     */
    private fun clearRouteState() {
        _pendingRoute = null
        _state.value = SimulationState()
    }
}
