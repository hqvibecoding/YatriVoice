package com.example.domain.model

enum class IndianLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val ttsLocaleTag: String
) {
    ENGLISH("en", "English", "English", "en-IN"),
    HINDI("hi", "Hindi", "हिन्दी", "hi-IN"),
    TAMIL("ta", "Tamil", "தமிழ்", "ta-IN"),
    TELUGU("te", "Telugu", "తెలుగు", "te-IN"),
    BENGALI("bn", "Bengali", "বাংলা", "bn-IN"),
    MARATHI("mr", "Marathi", "मराठी", "mr-IN"),
    GUJARATI("gu", "Gujarati", "ગુજરાતી", "gu-IN"),
    KANNADA("kn", "Kannada", "ಕನ್ನಡ", "kn-IN");

    companion object {
        fun fromCode(code: String?): IndianLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

enum class AudienceScope(val wireValue: String, val label: String) {
    TRAIN_JOURNEY("TRAIN_JOURNEY", "Train Journey"),
    COACH("COACH", "Coach Only"),
    STATION_WIDE("STATION_WIDE", "Station Wide"),
    STATION_PLATFORM("STATION_PLATFORM", "Station Platform"),
    TRAIN_AT_PLATFORM("TRAIN_AT_PLATFORM", "Train at Platform");

    companion object {
        fun fromWire(value: String?): AudienceScope =
            entries.firstOrNull { it.wireValue == value } ?: TRAIN_JOURNEY
    }
}

enum class PostStatus(val wireValue: String) {
    ACTIVE("ACTIVE"),
    RESOLVED("RESOLVED"),
    EXPIRED("EXPIRED")
}

object PostCategories {
    val ALL: List<String> = listOf(
        "Safety & Lost Items",
        "Bathroom & Cleanliness",
        "Food & Catering",
        "Train Delay",
        "Platform Update",
        "Crowding",
        "Passenger Help",
        "General Discussion"
    )
}

data class Station(
    val id: String,
    val code: String,
    val name: String,
    val city: String,
    val latitude: Double,
    val longitude: Double,
    val platforms: List<String>
)

data class TrainStop(
    val trainId: String,
    val stationCode: String,
    val stationName: String,
    val stopSequence: Int,
    val scheduledArrivalIst: String,
    val scheduledDepartureIst: String,
    val dayOffset: Int = 0
)

data class Train(
    val id: String,
    val number: String,
    val name: String,
    val trainType: String,
    val directionLabel: String,
    val directionCode: String,
    val stops: List<TrainStop>,
    val coaches: List<String>
)

enum class LiveDataState(val badgeLabel: String, val displayTitle: String) {
    LIVE("LIVE", "Live Telemetry"),
    STALE("STALE", "Stale Cached Data"),
    SCHEDULED_ONLY("SCHEDULED ONLY", "Scheduled Timetable Only"),
    UNCONFIRMED("UNCONFIRMED", "Unconfirmed"),
    UNAVAILABLE("UNAVAILABLE", "Live Data Unavailable"),
    CANCELLED("CANCELLED", "Train Cancelled"),
    DIVERTED("DIVERTED", "Route Diverted"),
    COMPLETED("COMPLETED", "Arrived / Completed")
}

enum class DataClassification(val label: String) {
    LIVE_ACTUAL("Live Provider Telemetry"),
    SCHEDULED_TIMETABLE("Curated Static Timetable"),
    STALE_CACHE("Stale Cached Snapshot"),
    UNAVAILABLE("No Authorized Feed Configured")
}

enum class LiveConfirmationStatus(val label: String) {
    CONFIRMED("Confirmed"),
    UNCONFIRMED("Unknown / Unconfirmed"),
    STALE("Stale — Unconfirmed")
}

enum class RunWindowState(val label: String) {
    STARTED_EARLIER_RUNNING("Started Earlier • Still Running"),
    DEPARTING_TODAY("Departing Today"),
    ALREADY_DEPARTED_TODAY("Already Departed Today"),
    UPCOMING_LATER("Upcoming Service"),
    ARRIVED_COMPLETED("Arrived / Completed"),
    CANCELLED("Cancelled"),
    DIVERTED("Diverted")
}

/**
 * Unique identity for a specific train run on a given originating service date and direction.
 */
data class TrainRun(
    val trainRunId: String,
    val trainId: String,
    val trainNumber: String,
    val trainName: String,
    val serviceDate: String,
    val directionCode: String,
    val directionLabel: String,
    val status: String = "SCHEDULED",
    val providerTripId: String = ""
) {
    companion object {
        fun buildId(trainId: String, serviceDate: String, directionCode: String): String =
            "TRN_${trainId.trim()}_${serviceDate.trim()}_${directionCode.trim().uppercase()}"
    }
}

data class TrainRunScheduleOption(
    val train: Train,
    val originServiceDate: String,
    val trainRunId: String,
    val windowState: RunWindowState,
    val timingSummary: String,
    val firstDepartureMillis: Long,
    val lastArrivalMillis: Long
)

data class TrainRunningStatus(
    val trainRunId: String,
    val trainId: String,
    val serviceDate: String,
    val currentStationCode: String?,
    val delayMinutes: Int?,
    val summary: String,
    val source: String,
    val observedAtIst: String,
    val lastUpdatedIst: String,
    val observedAtMillis: Long,
    val lastUpdatedAtMillis: Long,
    val expiresAtMillis: Long,
    val state: LiveDataState,
    val providerTripId: String = "",
    val destinationCode: String? = null,
    val nextStationCode: String? = null,
    val isVerifiedArrival: Boolean = false,
    val isCancelled: Boolean = false,
    val isDiverted: Boolean = false,
    val confidenceLabel: String = "Unavailable",
    val dataClassification: DataClassification = DataClassification.UNAVAILABLE
) {
    fun effectiveState(nowMillis: Long = System.currentTimeMillis()): LiveDataState = when {
        isCancelled || state == LiveDataState.CANCELLED -> LiveDataState.CANCELLED
        isDiverted || state == LiveDataState.DIVERTED -> LiveDataState.DIVERTED
        state == LiveDataState.COMPLETED -> LiveDataState.COMPLETED
        state == LiveDataState.LIVE && expiresAtMillis <= nowMillis -> LiveDataState.STALE
        else -> state
    }

    fun isVerifiedArrivalAt(targetDestinationCode: String?): Boolean {
        val currentState = effectiveState()
        if (!isVerifiedArrival) return false
        if (currentState != LiveDataState.LIVE && currentState != LiveDataState.COMPLETED) return false
        if (targetDestinationCode.isNullOrBlank()) return true
        return destinationCode.equals(targetDestinationCode, ignoreCase = true) ||
            currentStationCode.equals(targetDestinationCode, ignoreCase = true)
    }
}

data class StationArrivalDeparture(
    val stationCode: String,
    val trainId: String,
    val trainNumber: String,
    val trainName: String,
    val directionLabel: String,
    val scheduledArrivalIst: String,
    val scheduledDepartureIst: String,
    val expectedPlatform: String?,
    val delayMinutes: Int?,
    val source: String,
    val observedAtIst: String,
    val lastUpdatedIst: String,
    val expiresAtMillis: Long,
    val state: LiveDataState,
    val originServiceDate: String = "",
    val dayOffset: Int = 0,
    val isCancelled: Boolean = false,
    val isDiverted: Boolean = false,
    val dataClassification: DataClassification = DataClassification.SCHEDULED_TIMETABLE
)

data class StationBoardSnapshot(
    val stationCode: String,
    val serviceDate: String,
    val arrivalsDepartures: List<StationArrivalDeparture>,
    val source: String,
    val observedAtIst: String,
    val lastUpdatedIst: String,
    val observedAtMillis: Long = 0L,
    val lastUpdatedAtMillis: Long = 0L,
    val expiresAtMillis: Long,
    val state: LiveDataState,
    val dataClassification: DataClassification = DataClassification.SCHEDULED_TIMETABLE
) {
    fun effectiveState(nowMillis: Long = System.currentTimeMillis()): LiveDataState =
        if (state == LiveDataState.LIVE && expiresAtMillis <= nowMillis) LiveDataState.STALE else state
}

data class PlatformAssignment(
    val stationCode: String,
    val trainId: String,
    val serviceDate: String,
    val platformNumber: String?,
    val delayMinutes: Int?,
    val runningSummary: String,
    val dataSource: String,
    val lastUpdatedIst: String,
    val expiresAtMillis: Long,
    val confirmationStatus: LiveConfirmationStatus,
    val trainRunId: String = "",
    val observedAtIst: String = lastUpdatedIst,
    val observedAtMillis: Long = 0L,
    val lastUpdatedAtMillis: Long = 0L,
    val liveState: LiveDataState = when (confirmationStatus) {
        LiveConfirmationStatus.CONFIRMED -> LiveDataState.LIVE
        LiveConfirmationStatus.STALE -> LiveDataState.STALE
        LiveConfirmationStatus.UNCONFIRMED -> LiveDataState.UNCONFIRMED
    },
    val providerTripId: String = "",
    val dataClassification: DataClassification = DataClassification.UNAVAILABLE,
    val confidenceLabel: String = "Unconfirmed"
) {
    fun effectiveLiveState(nowMillis: Long = System.currentTimeMillis()): LiveDataState {
        if (liveState == LiveDataState.CANCELLED) return LiveDataState.CANCELLED
        if (liveState == LiveDataState.DIVERTED) return LiveDataState.DIVERTED
        if (liveState == LiveDataState.COMPLETED) return LiveDataState.COMPLETED
        if (liveState == LiveDataState.SCHEDULED_ONLY) return LiveDataState.SCHEDULED_ONLY
        if (platformNumber.isNullOrBlank() || liveState == LiveDataState.UNAVAILABLE) {
            return LiveDataState.UNAVAILABLE
        }
        if (confirmationStatus == LiveConfirmationStatus.UNCONFIRMED || liveState == LiveDataState.UNCONFIRMED) {
            return LiveDataState.UNCONFIRMED
        }
        if (expiresAtMillis <= nowMillis || liveState == LiveDataState.STALE) {
            return LiveDataState.STALE
        }
        return LiveDataState.LIVE
    }

    fun isExpiredOrUnavailable(nowMillis: Long = System.currentTimeMillis()): Boolean =
        platformNumber.isNullOrBlank() ||
            confirmationStatus != LiveConfirmationStatus.CONFIRMED ||
            effectiveLiveState(nowMillis) != LiveDataState.LIVE
}

