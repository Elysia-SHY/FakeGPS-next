package com.mockrun.app.ui.viewmodel

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mockrun.app.core.data.db.TrackSummary
import com.mockrun.app.core.data.db.TrackPayloadReadException
import com.mockrun.app.core.data.repository.RouteRepository
import com.mockrun.app.core.data.repository.TrackRepository
import com.mockrun.app.core.location.SimulationStateRepository
import com.mockrun.app.core.location.TrackRecordService
import com.mockrun.app.core.location.TrackRecordState
import com.mockrun.app.domain.model.Route
import com.mockrun.app.domain.model.SimulationStatus
import com.mockrun.app.util.Diag
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class TrackViewModel @Inject constructor(
    private val trackRepository: TrackRepository,
    private val routeRepository: RouteRepository,
    private val stateRepo: SimulationStateRepository
) : ViewModel() {

    companion object {
        private const val TAG = "TrackViewModel"
    }

    val tracks: StateFlow<List<TrackSummary>> = trackRepository.summaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val isRecording: StateFlow<Boolean> = TrackRecordState.isRecording
    val distanceMeters: StateFlow<Double> = TrackRecordState.distanceMeters
    val pointCount: StateFlow<Int> = TrackRecordState.pointCount
    val startedAt: StateFlow<Long> = TrackRecordState.startedAt
    private val _isConvertingTrack = MutableStateFlow(false)
    val isConvertingTrack: StateFlow<Boolean> = _isConvertingTrack.asStateFlow()

    /** 录制与巡航/单点/摇杆互斥——录到的必须是真的定位。 */
    fun start(context: Context, onBlocked: (String) -> Unit) {
        val status = stateRepo.currentState.status
        val mockPrefs = context.getSharedPreferences(TrackRecordState.PREFS_MOCK_SERVICE, Context.MODE_PRIVATE)
        val mockRunning = status is SimulationStatus.Running ||
            status is SimulationStatus.Paused ||
            stateRepo.isPointMockActive.value ||
            stateRepo.isJoystickActive.value ||
            mockPrefs.getBoolean(TrackRecordState.KEY_IS_SIMULATION_ACTIVE, false) ||
            mockPrefs.getBoolean(TrackRecordState.KEY_IS_POINT_MOCK_ACTIVE, false)
        if (mockRunning) {
            onBlocked("正在巡航 / 单点 / 摇杆中，先停止模拟再录制")
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            onBlocked("请先允许精确定位，再开始录制")
            return
        }
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TrackRecordService::class.java).apply {
                    action = TrackRecordService.ACTION_START
                }
            )
        }.onFailure {
            Diag.w(TAG, "启动录制服务失败", it)
            onBlocked("启动录制失败：${it.message ?: "未知错误"}")
        }
    }

    fun stop(context: Context) {
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, TrackRecordService::class.java).apply {
                    action = TrackRecordService.ACTION_STOP
                }
            )
        }.onFailure { Diag.w(TAG, "停止录制失败", it) }
    }

    fun toggleFavorite(item: TrackSummary) {
        viewModelScope.launch { trackOperation("收藏轨迹") { trackRepository.setFavorite(item.id, !item.isFavorite) } }
    }

    fun delete(id: Long) {
        viewModelScope.launch { trackOperation("删除轨迹") { trackRepository.delete(id) } }
    }

    /** 轨迹 → 巡航路线；成功回调里拿到的 Route 已带数据库 id。 */
    fun convertToRoute(
        item: TrackSummary,
        onFailure: ((String) -> Unit)? = null,
        onResult: (Route?) -> Unit
    ) {
        if (!_isConvertingTrack.compareAndSet(expect = false, update = true)) return
        viewModelScope.launch {
            var failure: String? = null
            val saved = try {
                val full = trackRepository.getTrack(item.id)
                val route = if (full == null) null else withContext(Dispatchers.Default) { trackRepository.toRoute(full) }
                when {
                    full == null -> {
                        failure = "轨迹不存在，可能已删除"
                        null
                    }
                    route == null -> {
                        failure = "轨迹点数不足，无法生成路线"
                        null
                    }
                    else -> {
                        val newId = routeRepository.saveRoute(route)
                        if (newId > 0) route.copy(id = newId) else {
                            failure = "路线保存失败，请检查存储空间"
                            null
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (incomplete: TrackPayloadReadException) {
                failure = incomplete.message
                null
            } catch (e: Exception) {
                Diag.w(TAG, "轨迹转路线失败: ${e.javaClass.simpleName}")
                null
            } finally {
                _isConvertingTrack.value = false
            }
            if (saved == null && onFailure != null) {
                onFailure(failure ?: "无法生成路线，原始轨迹未更改")
            } else {
                onResult(saved)
            }
        }
    }

    private suspend fun <T> trackOperation(label: String, block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (e: Exception) {
        Diag.w(TAG, label, e)
        null
    }
}
