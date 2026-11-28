package com.example.data.rail

import com.example.core.TimeUtils
import com.example.data.remote.PgPlatformAssignmentDto
import com.example.data.remote.PgStationArrivalDto
import com.example.data.remote.PgTrainRunningStatusDto
import com.example.data.remote.YatriVoiceBackendApi
import com.example.data.remote.withExponentialBackoff
import com.example.domain.model.DataClassification
import com.example.domain.model.LiveConfirmationStatus
import com.example.domain.model.LiveDataState
import com.example.domain.model.PlatformAssignment
import com.example.domain.model.StationArrivalDeparture
import com.example.domain.model.StationBoardSnapshot
import com.example.domain.model.TrainRun
import com.example.domain.model.TrainRunningStatus
import com.google.firebase.Timestamp
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Abstraction for authorized railway live data sources (NTES/CRIS/IRCTC partner APIs or backend proxy).
 * Implementations must normalize responses with provenance, observation timestamps, and expiry.
 * Private website/app scraping is strictly prohibited.
 */
interface RailwayDataProvider {
    suspend fun getTrainRunningStatus(trainRun: TrainRun): TrainRunningStatus
    suspend fun getStationBoard(stationCode: String, serviceDate: String): StationBoardSnapshot
    suspend fun getPlatformAssignment(stationCode: String, trainRun: TrainRun): PlatformAssignment
}

/**
 * Safe fallback provider backed solely by curated static railway timetables.
 * Never fabricates live delays or unconfirmed platform numbers; clearly surfaces SCHEDULED ONLY / UNAVAILABLE.
 */
class CuratedScheduleRailwayDataProvider(
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : RailwayDataProvider {

    override suspend fun getTrainRunningStatus(trainRun: TrainRun): TrainRunningStatus {
        val now = clockMillis()
        val nowIst = TimeUtils.formatIstTime(Timestamp(Date(now)))
        val train = IndianRailCatalog.findTrain(trainRun.trainId)
        val ordered = train?.let { IndianRailCatalog.stopsWithDayOffsets(it) }.orEmpty()
        val firstStop = ordered.firstOrNull()
        val lastStop = ordered.lastOrNull()
        val scheduleHint = if (firstStop != null && lastStop != null) {
            "LIVE STATUS UNAVAILABLE (Scheduled Only) • ${firstStop.stationCode} (${firstStop.scheduledDepartureIst}) → ${lastStop.stationCode} (${lastStop.scheduledArrivalIst})"
        } else {
            "LIVE STATUS UNAVAILABLE • Curated static timetable only"
        }

        return TrainRunningStatus(
            trainRunId = trainRun.trainRunId,
            trainId = trainRun.trainId,
            serviceDate = trainRun.serviceDate,
            currentStationCode = null,
            delayMinutes = null,
            summary = scheduleHint,
            source = "Curated Static Timetable (No live partner API connected)",
            observedAtIst = nowIst,
            lastUpdatedIst = nowIst,
            observedAtMillis = now,
            lastUpdatedAtMillis = now,
            expiresAtMillis = now + CURATED_TIMETABLE_TTL_MS,
            state = LiveDataState.SCHEDULED_ONLY,
            destinationCode = lastStop?.stationCode,
            confidenceLabel = "Static Timetable Only",
            dataClassification = DataClassification.SCHEDULED_TIMETABLE
        )
    }

    override suspend fun getStationBoard(stationCode: String, serviceDate: String): StationBoardSnapshot {
        val now = clockMillis()
        val nowIst = TimeUtils.formatIstTime(Timestamp(Date(now)))
        val normalizedCode = stationCode.trim().uppercase()
        val trains = IndianRailCatalog.trainsAtStation(normalizedCode)

        val entries = trains.mapNotNull { train ->
            val ordered = IndianRailCatalog.stopsWithDayOffsets(train)
            val stop = ordered.firstOrNull { it.stationCode.equals(normalizedCode, ignoreCase = true) }
                ?: return@mapNotNull null
            StationArrivalDeparture(
                stationCode = normalizedCode,
                trainId = train.id,
                trainNumber = train.number,
                trainName = train.name,
                directionLabel = train.directionLabel,
                scheduledArrivalIst = stop.scheduledArrivalIst,
                scheduledDepartureIst = stop.scheduledDepartureIst,
                expectedPlatform = null,
                delayMinutes = null,
                source = "Curated Static Timetable (Live arrivals unavailable)",
                observedAtIst = nowIst,
                lastUpdatedIst = nowIst,
                expiresAtMillis = now + CURATED_TIMETABLE_TTL_MS,
                state = LiveDataState.SCHEDULED_ONLY,
                originServiceDate = serviceDate,
                dayOffset = stop.dayOffset,
                dataClassification = DataClassification.SCHEDULED_TIMETABLE
            )
        }.sortedWith(
            compareBy<StationArrivalDeparture> { it.dayOffset }
                .thenBy {
                    it.scheduledDepartureIst.takeIf { t -> t != "--" } ?: it.scheduledArrivalIst
                }
        )

        return StationBoardSnapshot(
            stationCode = normalizedCode,
            serviceDate = serviceDate,
            arrivalsDepartures = entries,
            source = "Curated Static Timetable (Live station board unavailable)",
            observedAtIst = nowIst,
            lastUpdatedIst = nowIst,
            observedAtMillis = now,
            lastUpdatedAtMillis = now,
            expiresAtMillis = now + CURATED_TIMETABLE_TTL_MS,
            state = LiveDataState.SCHEDULED_ONLY,
            dataClassification = DataClassification.SCHEDULED_TIMETABLE
        )
    }

    override suspend fun getPlatformAssignment(stationCode: String, trainRun: TrainRun): PlatformAssignment {
        val now = clockMillis()
        val nowIst = TimeUtils.formatIstTime(Timestamp(Date(now)))
        val normalizedCode = stationCode.trim().uppercase()

        return PlatformAssignment(
            stationCode = normalizedCode,
            trainId = trainRun.trainId,
            serviceDate = trainRun.serviceDate,
            platformNumber = null,
            delayMinutes = null,
            runningSummary = "LIVE PLATFORM UNAVAILABLE • Connect backend rail proxy for verified platform numbers",
            dataSource = "No Authorized Live Platform Feed Configured",
            lastUpdatedIst = nowIst,
            expiresAtMillis = now,
            confirmationStatus = LiveConfirmationStatus.UNCONFIRMED,
            trainRunId = trainRun.trainRunId,
            observedAtIst = nowIst,
            observedAtMillis = now,
            lastUpdatedAtMillis = now,
            liveState = LiveDataState.UNAVAILABLE,
            dataClassification = DataClassification.UNAVAILABLE,
            confidenceLabel = "Unavailable (No Live Feed)"
        )
    }

    private companion object {
        const val CURATED_TIMETABLE_TTL_MS = 24 * 60 * 60_000L
    }
}

/**
 * Authorized API provider backed by the centralized YatriVoice backend proxy + tiered TTL cache,
 * single-flight per-key request coalescing, and circuit-breaker downgrade protection.
 * Automatically downgrades expired/failed cached responses to STALE and falls back cleanly
 * to SCHEDULED_ONLY / UNAVAILABLE when no authorized live API is configured or reachable.
 */
class AuthorizedBackendRailwayDataProvider(
    private val backendApi: YatriVoiceBackendApi? = null,
    private val fallback: RailwayDataProvider = CuratedScheduleRailwayDataProvider(),
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) : RailwayDataProvider {

    private val runningCache = ConcurrentHashMap<String, TrainRunningStatus>()
    private val boardCache = ConcurrentHashMap<String, StationBoardSnapshot>()
    private val platformCache = ConcurrentHashMap<String, PlatformAssignment>()

    private val keyLocks = ConcurrentHashMap<String, Mutex>()
    private val consecutiveFailures = AtomicInteger(0)
    private val circuitOpenUntilMs = AtomicLong(0L)

    private fun lockFor(key: String): Mutex =
        keyLocks.computeIfAbsent(key) { Mutex() }

    private fun isCircuitOpen(now: Long): Boolean =
        circuitOpenUntilMs.get() > now

    private fun recordSuccess() {
        consecutiveFailures.set(0)
        circuitOpenUntilMs.set(0L)
    }

    private fun recordFailure(now: Long) {
        if (consecutiveFailures.incrementAndGet() >= CIRCUIT_FAILURE_THRESHOLD) {
            circuitOpenUntilMs.set(now + CIRCUIT_COOLDOWN_MS)
        }
    }

    override suspend fun getTrainRunningStatus(trainRun: TrainRun): TrainRunningStatus {
        val lock = lockFor("run_${trainRun.trainRunId}")
        return lock.withLock {
            val now = clockMillis()
            val cached = runningCache[trainRun.trainRunId]
            if (cached != null && isReusableFreshCache(cached.state, cached.expiresAtMillis, now)) {
                return@withLock cached
            }

            val api = backendApi
            if (api != null && !isCircuitOpen(now)) {
                val remote = runCatching {
                    withExponentialBackoff { api.getTrainRunningStatus(trainRun.trainRunId) }
                }.onSuccess {
                    recordSuccess()
                }.onFailure {
                    recordFailure(now)
                }.getOrNull()
                if (remote != null) {
                    val normalized = normalizeRunningStatus(remote, now)
                    runningCache[trainRun.trainRunId] = normalized
                    return@withLock normalized
                }
            }

            if (cached != null) {
                return@withLock cached.copy(
                    state = if (cached.state == LiveDataState.CANCELLED || cached.state == LiveDataState.DIVERTED || cached.state == LiveDataState.COMPLETED) {
                        cached.state
                    } else {
                        LiveDataState.STALE
                    },
                    dataClassification = DataClassification.STALE_CACHE,
                    confidenceLabel = "Stale Cached Snapshot",
                    summary = if (cached.summary.startsWith("STALE CACHE")) cached.summary else "STALE CACHE • ${cached.summary}"
                )
            }
            fallback.getTrainRunningStatus(trainRun)
        }
    }

    override suspend fun getStationBoard(stationCode: String, serviceDate: String): StationBoardSnapshot {
        val code = stationCode.trim().uppercase()
        val key = "${code}_$serviceDate"
        val lock = lockFor("board_$key")
        return lock.withLock {
            val now = clockMillis()
            val cached = boardCache[key]
            if (cached != null && isReusableFreshCache(cached.state, cached.expiresAtMillis, now)) {
                return@withLock cached
            }

            val api = backendApi
            if (api != null && !isCircuitOpen(now)) {
                val remoteList = runCatching {
                    withExponentialBackoff { api.getStationBoard(code, serviceDate) }
                }.onSuccess {
                    recordSuccess()
                }.onFailure {
                    recordFailure(now)
                }.getOrNull()
                if (remoteList != null) {
                    val normalized = normalizeStationBoard(code, serviceDate, remoteList, now)
                    boardCache[key] = normalized
                    return@withLock normalized
                }
            }

            if (cached != null) {
                return@withLock cached.copy(
                    state = LiveDataState.STALE,
                    dataClassification = DataClassification.STALE_CACHE
                )
            }
            fallback.getStationBoard(code, serviceDate)
        }
    }

    override suspend fun getPlatformAssignment(stationCode: String, trainRun: TrainRun): PlatformAssignment {
        val code = stationCode.trim().uppercase()
        val key = "${trainRun.trainRunId}_$code"
        val lock = lockFor("pf_$key")
        return lock.withLock {
            val now = clockMillis()
            val cached = platformCache[key]
            if (cached != null && !cached.isExpiredOrUnavailable(now) && cached.expiresAtMillis > now) {
                return@withLock cached
            }

            val api = backendApi
            if (api != null && !isCircuitOpen(now)) {
                val remote = runCatching {
                    withExponentialBackoff {
                        api.getPlatformAssignment(code, trainRun.trainId, trainRun.serviceDate)
                    }
                }.onSuccess {
                    recordSuccess()
                }.onFailure {
                    recordFailure(now)
                }.getOrNull()
                if (remote != null) {
                    val normalized = normalizePlatformAssignment(remote, trainRun.trainRunId, now)
                    platformCache[key] = normalized
                    return@withLock normalized
                }
            }

            if (cached != null && !cached.platformNumber.isNullOrBlank()) {
                return@withLock cached.copy(
                    confirmationStatus = LiveConfirmationStatus.STALE,
                    liveState = LiveDataState.STALE,
                    dataClassification = DataClassification.STALE_CACHE,
                    confidenceLabel = "Stale Cached Platform",
                    runningSummary = "STALE PLATFORM DATA • Last observed ${cached.observedAtIst}"
                )
            }
            fallback.getPlatformAssignment(code, trainRun)
        }
    }

    private fun isReusableFreshCache(state: LiveDataState, expiresAtMillis: Long, now: Long): Boolean {
        if (expiresAtMillis <= now) return false
        return state in setOf(
            LiveDataState.LIVE,
            LiveDataState.CANCELLED,
            LiveDataState.DIVERTED,
            LiveDataState.COMPLETED,
            LiveDataState.SCHEDULED_ONLY
        )
    }

    fun normalizeRunningStatus(dto: PgTrainRunningStatusDto, nowMillis: Long = clockMillis()): TrainRunningStatus {
        val observedMs = parseIsoMillis(dto.observedAt) ?: nowMillis
        val updatedMs = parseIsoMillis(dto.lastUpdatedAt) ?: nowMillis
        val parsedExp = parseIsoMillis(dto.expiresAt)
        val rawState = parseLiveState(dto.status, parsedExp != null && parsedExp <= nowMillis, dto.isCancelled, dto.isDiverted)
        val defaultTtl = if (rawState == LiveDataState.SCHEDULED_ONLY) CURATED_TIMETABLE_TTL_MS else RUNNING_STATUS_TTL_MS
        val expiresMs = parsedExp ?: (nowMillis + defaultTtl)
        val classification = parseDataClassification(dto.dataClassification, rawState)
        val isCompletedOrVerified = dto.isVerifiedArrival || rawState == LiveDataState.COMPLETED

        return TrainRunningStatus(
            trainRunId = dto.trainRunId,
            trainId = dto.trainId,
            serviceDate = dto.serviceDate,
            currentStationCode = dto.currentStationCode,
            delayMinutes = dto.delayMinutes,
            summary = dto.summary.ifBlank { "LIVE STATUS UNAVAILABLE" },
            source = dto.source.ifBlank { "Authorized Rail Proxy" },
            observedAtIst = TimeUtils.formatIstTime(Timestamp(Date(observedMs))),
            lastUpdatedIst = TimeUtils.formatIstTime(Timestamp(Date(updatedMs))),
            observedAtMillis = observedMs,
            lastUpdatedAtMillis = updatedMs,
            expiresAtMillis = expiresMs,
            state = rawState,
            providerTripId = dto.providerTripId.orEmpty(),
            destinationCode = dto.destinationCode,
            nextStationCode = dto.nextStationCode,
            isVerifiedArrival = isCompletedOrVerified,
            isCancelled = dto.isCancelled || rawState == LiveDataState.CANCELLED,
            isDiverted = dto.isDiverted || rawState == LiveDataState.DIVERTED,
            confidenceLabel = dto.confidenceLabel?.takeIf { it.isNotBlank() } ?: defaultConfidenceFor(rawState),
            dataClassification = classification
        )
    }

    fun normalizeStationBoard(
        stationCode: String,
        serviceDate: String,
        dtos: List<PgStationArrivalDto>,
        nowMillis: Long = clockMillis()
    ): StationBoardSnapshot {
        val nowIst = TimeUtils.formatIstTime(Timestamp(Date(nowMillis)))
        val items = dtos.map { dto ->
            val obsMs = parseIsoMillis(dto.observedAt) ?: nowMillis
            val updMs = parseIsoMillis(dto.lastUpdatedAt) ?: nowMillis
            val parsedExp = parseIsoMillis(dto.expiresAt)
            val expMs = parsedExp ?: (nowMillis + STATION_BOARD_PF_TTL_MS)
            val train = IndianRailCatalog.findTrain(dto.trainId)
            val orderedStops = train?.let { IndianRailCatalog.stopsWithDayOffsets(it) }.orEmpty()
            val stop = orderedStops.firstOrNull { it.stationCode.equals(stationCode, ignoreCase = true) }
            val state = parseLiveState(dto.status, parsedExp != null && parsedExp <= nowMillis)
            StationArrivalDeparture(
                stationCode = dto.stationCode,
                trainId = dto.trainId,
                trainNumber = train?.number ?: dto.trainId,
                trainName = dto.trainName,
                directionLabel = train?.directionLabel ?: "",
                scheduledArrivalIst = dto.scheduledArrivalIst?.takeIf { it.isNotBlank() } ?: stop?.scheduledArrivalIst ?: "--",
                scheduledDepartureIst = dto.scheduledDepartureIst?.takeIf { it.isNotBlank() } ?: stop?.scheduledDepartureIst ?: "--",
                expectedPlatform = dto.expectedPlatform,
                delayMinutes = dto.delayMinutes,
                source = dto.source,
                observedAtIst = TimeUtils.formatIstTime(Timestamp(Date(obsMs))),
                lastUpdatedIst = TimeUtils.formatIstTime(Timestamp(Date(updMs))),
                expiresAtMillis = expMs,
                state = state,
                originServiceDate = serviceDate,
                dayOffset = maxOf(dto.dayOffset, stop?.dayOffset ?: 0),
                isCancelled = state == LiveDataState.CANCELLED,
                isDiverted = state == LiveDataState.DIVERTED,
                dataClassification = parseDataClassification(dto.dataClassification, state)
            )
        }
        val latestExpiry = items.minOfOrNull { it.expiresAtMillis } ?: (nowMillis + STATION_BOARD_PF_TTL_MS)
        val firstSource = items.firstOrNull()?.source ?: "Authorized Station Board API"
        val boardState = when {
            items.isEmpty() -> LiveDataState.UNAVAILABLE
            items.any { it.state == LiveDataState.LIVE } -> if (latestExpiry <= nowMillis) LiveDataState.STALE else LiveDataState.LIVE
            items.any { it.state == LiveDataState.STALE } -> LiveDataState.STALE
            else -> items.first().state
        }
        return StationBoardSnapshot(
            stationCode = stationCode,
            serviceDate = serviceDate,
            arrivalsDepartures = items,
            source = firstSource,
            observedAtIst = items.firstOrNull()?.observedAtIst ?: nowIst,
            lastUpdatedIst = items.firstOrNull()?.lastUpdatedIst ?: nowIst,
            observedAtMillis = nowMillis,
            lastUpdatedAtMillis = nowMillis,
            expiresAtMillis = latestExpiry,
            state = boardState,
            dataClassification = parseDataClassification(dtos.firstOrNull()?.dataClassification, boardState)
        )
    }

    fun normalizePlatformAssignment(
        dto: PgPlatformAssignmentDto,
        trainRunId: String,
        nowMillis: Long = clockMillis()
    ): PlatformAssignment {
        val obsMs = parseIsoMillis(dto.observedAt ?: dto.lastUpdatedAt) ?: nowMillis
        val updMs = parseIsoMillis(dto.lastUpdatedAt) ?: nowMillis
        val parsedExp = parseIsoMillis(dto.expiresAt)
        val expMs = parsedExp ?: (nowMillis + STATION_BOARD_PF_TTL_MS)
        val rawState = parseLiveState(dto.status, parsedExp != null && parsedExp <= nowMillis)
        val state = if (dto.platform.isNullOrBlank() && rawState == LiveDataState.LIVE) {
            LiveDataState.UNCONFIRMED
        } else {
            rawState
        }
        val confirm = when (state) {
            LiveDataState.LIVE -> LiveConfirmationStatus.CONFIRMED
            LiveDataState.STALE -> LiveConfirmationStatus.STALE
            LiveDataState.UNCONFIRMED,
            LiveDataState.UNAVAILABLE,
            LiveDataState.SCHEDULED_ONLY,
            LiveDataState.CANCELLED,
            LiveDataState.DIVERTED,
            LiveDataState.COMPLETED -> LiveConfirmationStatus.UNCONFIRMED
        }
        val delayNote = dto.delayMinutes?.let { if (it > 0) "Running ~$it min late" else "On time" }.orEmpty()
        return PlatformAssignment(
            stationCode = dto.stationId,
            trainId = dto.trainId,
            serviceDate = dto.serviceDate,
            platformNumber = dto.platform,
            delayMinutes = dto.delayMinutes,
            runningSummary = dto.summary?.takeIf { it.isNotBlank() }
                ?: if (delayNote.isNotBlank()) delayNote else "Platform update from ${dto.source}",
            dataSource = dto.source,
            lastUpdatedIst = TimeUtils.formatIstTime(Timestamp(Date(updMs))),
            expiresAtMillis = expMs,
            confirmationStatus = confirm,
            trainRunId = dto.trainRunId ?: trainRunId,
            observedAtIst = TimeUtils.formatIstTime(Timestamp(Date(obsMs))),
            observedAtMillis = obsMs,
            lastUpdatedAtMillis = updMs,
            liveState = state,
            providerTripId = dto.providerTripId.orEmpty(),
            dataClassification = parseDataClassification(dto.dataClassification, state),
            confidenceLabel = dto.confidenceLabel?.takeIf { it.isNotBlank() } ?: defaultConfidenceFor(state)
        )
    }

    private fun parseLiveState(
        rawStatus: String,
        isExpired: Boolean,
        isCancelled: Boolean = false,
        isDiverted: Boolean = false
    ): LiveDataState {
        val normalized = rawStatus.trim().uppercase()
        return when {
            isCancelled || normalized == "CANCELLED" -> LiveDataState.CANCELLED
            isDiverted || normalized == "DIVERTED" -> LiveDataState.DIVERTED
            normalized == "COMPLETED" || normalized == "ARRIVED" -> LiveDataState.COMPLETED
            normalized == "SCHEDULED_ONLY" -> LiveDataState.SCHEDULED_ONLY
            normalized == "UNAVAILABLE" -> LiveDataState.UNAVAILABLE
            normalized == "UNCONFIRMED" -> LiveDataState.UNCONFIRMED
            isExpired || normalized == "STALE" -> LiveDataState.STALE
            normalized == "LIVE" || normalized == "CONFIRMED" -> LiveDataState.LIVE
            else -> LiveDataState.UNCONFIRMED
        }
    }

    private fun parseDataClassification(raw: String?, state: LiveDataState): DataClassification {
        return when (raw?.trim()?.uppercase()) {
            "LIVE_ACTUAL" -> DataClassification.LIVE_ACTUAL
            "SCHEDULED_TIMETABLE" -> DataClassification.SCHEDULED_TIMETABLE
            "STALE_CACHE" -> DataClassification.STALE_CACHE
            "UNAVAILABLE" -> DataClassification.UNAVAILABLE
            else -> when (state) {
                LiveDataState.LIVE, LiveDataState.CANCELLED, LiveDataState.DIVERTED, LiveDataState.COMPLETED -> DataClassification.LIVE_ACTUAL
                LiveDataState.STALE -> DataClassification.STALE_CACHE
                LiveDataState.SCHEDULED_ONLY -> DataClassification.SCHEDULED_TIMETABLE
                LiveDataState.UNCONFIRMED, LiveDataState.UNAVAILABLE -> DataClassification.UNAVAILABLE
            }
        }
    }

    private fun defaultConfidenceFor(state: LiveDataState): String = when (state) {
        LiveDataState.LIVE -> "Verified Live Partner Feed"
        LiveDataState.STALE -> "Stale Cached Snapshot"
        LiveDataState.SCHEDULED_ONLY -> "Static Timetable Only"
        LiveDataState.CANCELLED -> "Official Cancellation"
        LiveDataState.DIVERTED -> "Route Diverted"
        LiveDataState.COMPLETED -> "Verified Arrival"
        LiveDataState.UNCONFIRMED -> "Unconfirmed"
        LiveDataState.UNAVAILABLE -> "Unavailable"
    }

    private fun parseIsoMillis(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX"
        )
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.ENGLISH).parse(value)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private companion object {
        const val RUNNING_STATUS_TTL_MS = 90_000L
        const val STATION_BOARD_PF_TTL_MS = 180_000L
        const val CURATED_TIMETABLE_TTL_MS = 24 * 60 * 60_000L
        const val CIRCUIT_FAILURE_THRESHOLD = 3
        const val CIRCUIT_COOLDOWN_MS = 30_000L
    }
}
