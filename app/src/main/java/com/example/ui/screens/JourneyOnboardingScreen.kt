package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.DirectionsTransit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.TimeUtils
import com.example.data.rail.IndianRailCatalog
import com.example.data.rail.ProximityCheckResult
import com.example.domain.model.Station
import com.example.domain.model.Train
import com.example.ui.components.StationMapExplorer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JourneyOnboardingScreen(
    initialLanguageCode: String,
    proximityResult: ProximityCheckResult?,
    isMandatorySelection: Boolean = false,
    onRequestProximity: (Station) -> Unit,
    onCompleteTrainCheckIn: (
        trainId: String,
        trainName: String,
        serviceDate: String,
        direction: String,
        boardingCode: String,
        destCode: String,
        boardingSeq: Int,
        destSeq: Int,
        coach: String,
        pnrLast4: String,
        preferredLanguage: String
    ) -> Unit,
    onCompletePlatformCheckIn: (
        stationCode: String,
        stationName: String,
        platformNumber: String
    ) -> Unit,
    onCompleteStationWideCheckIn: ((
        stationCode: String,
        stationName: String
    ) -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Train, 1 = Station Platform
    var trainSearch by remember { mutableStateOf("") }
    var stationSearch by remember { mutableStateOf("") }
    var showAllTrains by remember { mutableStateOf(false) }
    var showAllStations by remember { mutableStateOf(false) }
    var showMap by remember { mutableStateOf(false) }

    val matchingTrains = remember(trainSearch) {
        val q = trainSearch.trim().lowercase()
        if (q.isBlank()) IndianRailCatalog.trains
        else IndianRailCatalog.trains.filter { tr ->
            tr.number.lowercase().contains(q) ||
                tr.name.lowercase().contains(q) ||
                tr.directionLabel.lowercase().contains(q) ||
                tr.stops.any { st ->
                    val stationCity = IndianRailCatalog.findStation(st.stationCode)?.city.orEmpty().lowercase()
                    st.stationCode.lowercase().contains(q) ||
                        st.stationName.lowercase().contains(q) ||
                        stationCity.contains(q)
                }
        }
    }
    var selectedTrain by remember { mutableStateOf(IndianRailCatalog.trains.firstOrNull()) }
    var boardingCode by remember(selectedTrain?.id) {
        mutableStateOf(selectedTrain?.stops?.firstOrNull()?.stationCode.orEmpty())
    }
    var destinationCode by remember(selectedTrain?.id) {
        mutableStateOf(selectedTrain?.stops?.lastOrNull()?.stationCode.orEmpty())
    }

    var platformStation by remember {
        mutableStateOf(IndianRailCatalog.findStation("SBC") ?: IndianRailCatalog.stations.first())
    }
    var selectedPlatformNumber by remember { mutableStateOf(platformStation.platforms.firstOrNull() ?: "1") }

    val filteredStations = remember(stationSearch) {
        val q = stationSearch.trim().lowercase()
        if (q.isBlank()) IndianRailCatalog.stations
        else IndianRailCatalog.stations.filter {
            it.code.lowercase().contains(q) ||
                it.name.lowercase().contains(q) ||
                it.city.lowercase().contains(q)
        }
    }
    val trainsAtSelectedPlatformStation = remember(platformStation.code) {
        IndianRailCatalog.trainsAtStation(platformStation.code)
    }

    val yesterdayDate = remember { TimeUtils.istServiceDate(-1) }
    val todayDate = remember { TimeUtils.istServiceDate(0) }
    val tomorrowDate = remember { TimeUtils.istServiceDate(1) }
    var selectedDate by remember { mutableStateOf(todayDate) }
    var coachNumber by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val operatingRunsNow = remember(trainSearch) {
        IndianRailCatalog.discoverTrainRunsForDateWindow(
            query = trainSearch,
            includeUpcomingTomorrow = false
        ).filter { it.windowState == com.example.domain.model.RunWindowState.STARTED_EARLIER_RUNNING }
    }

    val activeStationForGps = if (modeTab == 1) {
        platformStation
    } else {
        IndianRailCatalog.findStation(boardingCode) ?: IndianRailCatalog.stations.first()
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        val ok = granted[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            granted[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            onRequestProximity(activeStationForGps)
        } else {
            validationError = "Location skipped — select your train or station directly below."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Select Train or Railway Station",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isMandatorySelection) {
                            "Choose your station platform or active train first. Your posts & feed stay strictly isolated to that location."
                        } else {
                            "Switch your railway station platform or train journey anytime."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onDismiss != null && !isMandatorySelection) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("onboarding_close_btn")
                    ) { Text("Close") }
                }
            }

            if (isMandatorySelection) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Location required to enter YatriVoice — pick your Train Journey or Station Platform below.",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = modeTab == 0,
                    onClick = {
                        modeTab = 0
                        validationError = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    modifier = Modifier.testTag("onboarding_train_tab")
                ) {
                    Text("Train Journey")
                }
                SegmentedButton(
                    selected = modeTab == 1,
                    onClick = {
                        modeTab = 1
                        validationError = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    modifier = Modifier.testTag("onboarding_platform_tab")
                ) {
                    Text("Station Platform")
                }
            }

            if (modeTab == 0) {
                OutlinedTextField(
                    value = trainSearch,
                    onValueChange = { trainSearch = it },
                    label = { Text("Search train number, name, city, or station") },
                    placeholder = { Text("e.g. 12627, Bengaluru, Rajdhani, NDLS, MMCT") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (trainSearch.isNotEmpty()) {
                            IconButton(onClick = { trainSearch = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear train search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("train_search_input")
                )

                // Quick corridor chips for instant discovery
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("All", "Bengaluru", "New Delhi", "Mumbai", "Chennai", "Howrah", "Hyderabad").forEach { city ->
                        val active = (city == "All" && trainSearch.isBlank()) ||
                            trainSearch.equals(city, ignoreCase = true)
                        FilterChip(
                            selected = active,
                            onClick = { trainSearch = if (city == "All") "" else city },
                            label = { Text(city) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Select Train (${matchingTrains.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (matchingTrains.size > 6 && trainSearch.isBlank()) {
                        TextButton(onClick = { showAllTrains = !showAllTrains }) {
                            Text(if (showAllTrains) "Show less" else "Show all ${matchingTrains.size}")
                        }
                    }
                }

                if (operatingRunsNow.isNotEmpty()) {
                    Text(
                        text = "Overnight Trains Running Now (${operatingRunsNow.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        operatingRunsNow.take(8).forEach { runOpt ->
                            val isSelectedRun = selectedTrain?.id == runOpt.train.id && selectedDate == runOpt.originServiceDate
                            FilterChip(
                                selected = isSelectedRun,
                                onClick = {
                                    selectedTrain = runOpt.train
                                    selectedDate = runOpt.originServiceDate
                                },
                                label = {
                                    Text("${runOpt.train.number} • Started ${TimeUtils.formatServiceDateDisplayIst(runOpt.originServiceDate)}")
                                },
                                modifier = Modifier.testTag("overnight_run_chip_${runOpt.train.number}")
                            )
                        }
                    }
                }

                if (matchingTrains.isEmpty()) {
                    Text(
                        text = "No matching trains found. Try a train number (e.g. 12627, 12951) or station code (SBC, NDLS).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val displayedTrains = if (showAllTrains || trainSearch.isNotBlank()) {
                        matchingTrains
                    } else {
                        matchingTrains.take(6)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        displayedTrains.forEach { train ->
                            TrainChoiceCard(
                                train = train,
                                isSelected = selectedTrain?.id == train.id,
                                onClick = { selectedTrain = train }
                            )
                        }
                    }
                }

                val currentTrain = selectedTrain
                if (currentTrain != null && currentTrain.stops.size >= 2) {
                    Text("Boarding Station", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        currentTrain.stops.dropLast(1).forEach { stop ->
                            FilterChip(
                                selected = boardingCode == stop.stationCode,
                                onClick = {
                                    boardingCode = stop.stationCode
                                    val bIdx = currentTrain.stops.indexOfFirst { it.stationCode == stop.stationCode }
                                    val dIdx = currentTrain.stops.indexOfFirst { it.stationCode == destinationCode }
                                    if (dIdx <= bIdx) {
                                        destinationCode = currentTrain.stops.last().stationCode
                                    }
                                },
                                label = {
                                    Text("${stop.stationCode} • ${stop.stationName} (${stop.scheduledDepartureIst})")
                                }
                            )
                        }
                    }

                    val bSeq = currentTrain.stops.firstOrNull { it.stationCode == boardingCode }?.stopSequence
                        ?: currentTrain.stops.first().stopSequence
                    Text("Destination Station", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        currentTrain.stops.filter { it.stopSequence > bSeq }.forEach { stop ->
                            FilterChip(
                                selected = destinationCode == stop.stationCode,
                                onClick = { destinationCode = stop.stationCode },
                                label = {
                                    Text("${stop.stationCode} • ${stop.stationName} (${stop.scheduledArrivalIst})")
                                }
                            )
                        }
                    }
                }

                Text("Origin Service Date & Optional Coach", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedDate == yesterdayDate,
                        onClick = { selectedDate = yesterdayDate },
                        label = { Text("Yesterday (Overnight)") },
                        modifier = Modifier.testTag("date_chip_yesterday")
                    )
                    FilterChip(
                        selected = selectedDate == todayDate,
                        onClick = { selectedDate = todayDate },
                        label = { Text("Today") },
                        modifier = Modifier.testTag("date_chip_today")
                    )
                    FilterChip(
                        selected = selectedDate == tomorrowDate,
                        onClick = { selectedDate = tomorrowDate },
                        label = { Text("Tomorrow") },
                        modifier = Modifier.testTag("date_chip_tomorrow")
                    )
                }
                OutlinedTextField(
                    value = coachNumber,
                    onValueChange = { coachNumber = it.uppercase().take(6) },
                    label = { Text("Coach (Optional)") },
                    placeholder = { Text("e.g. B1") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coach_input")
                )

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Button(
                    onClick = {
                        val train = selectedTrain
                        if (train == null) {
                            validationError = "Please select a train first."
                            return@Button
                        }
                        val bStop = train.stops.firstOrNull { it.stationCode == boardingCode } ?: train.stops.first()
                        val dStop = train.stops.firstOrNull { it.stationCode == destinationCode } ?: train.stops.last()
                        val (finalBoard, finalDest) = if (bStop.stopSequence < dStop.stopSequence) {
                            bStop to dStop
                        } else {
                            train.stops.first() to train.stops.last()
                        }
                        onCompleteTrainCheckIn(
                            train.id,
                            train.name,
                            selectedDate,
                            train.directionLabel,
                            finalBoard.stationCode,
                            finalDest.stationCode,
                            finalBoard.stopSequence,
                            finalDest.stopSequence,
                            coachNumber,
                            "",
                            initialLanguageCode.ifBlank { "en" }
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("complete_train_checkin_button")
                ) {
                    Icon(Icons.Default.DirectionsTransit, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Confirm Train Journey")
                }
            } else {
                OutlinedTextField(
                    value = stationSearch,
                    onValueChange = { stationSearch = it },
                    label = { Text("Search any Indian railway station, code, or city") },
                    placeholder = { Text("e.g. SBC, Bengaluru, NDLS, CSMT, HWH, MAS") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (stationSearch.isNotEmpty()) {
                            IconButton(onClick = { stationSearch = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear station search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("station_search_input")
                )

                // Popular major Indian hubs strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("SBC", "NDLS", "CSMT", "MMCT", "MAS", "HWH", "SC", "PUNE", "ADI", "LKO", "PNBE").forEach { code ->
                        val st = IndianRailCatalog.findStation(code)
                        if (st != null) {
                            FilterChip(
                                selected = platformStation.code == st.code,
                                onClick = {
                                    platformStation = st
                                    selectedPlatformNumber = st.platforms.firstOrNull() ?: "1"
                                },
                                label = { Text("${st.code} • ${st.city}") }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Stations (${filteredStations.size} across India)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (filteredStations.size > 12) {
                        TextButton(onClick = { showAllStations = !showAllStations }) {
                            Text(if (showAllStations) "Show fewer" else "Show all ${filteredStations.size}")
                        }
                    }
                }

                val visibleStations = if (showAllStations || stationSearch.isNotBlank()) {
                    filteredStations.take(50)
                } else {
                    filteredStations.take(12)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    visibleStations.forEach { station ->
                        FilterChip(
                            selected = platformStation.code == station.code,
                            onClick = {
                                platformStation = station
                                selectedPlatformNumber = station.platforms.firstOrNull() ?: "1"
                            },
                            label = { Text("${station.code} • ${station.name}") }
                        )
                    }
                }

                Text(
                    text = "Select Platform at ${platformStation.code} (${platformStation.city})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    platformStation.platforms.forEach { pf ->
                        FilterChip(
                            selected = selectedPlatformNumber == pf,
                            onClick = { selectedPlatformNumber = pf },
                            label = { Text("Platform $pf") },
                            modifier = Modifier.testTag("platform_chip_$pf")
                        )
                    }
                }

                // Live / Scheduled Arrivals & Departures Preview at Selected Station
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Scheduled Trains at ${platformStation.code} (${trainsAtSelectedPlatformStation.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (trainsAtSelectedPlatformStation.isEmpty()) {
                            Text(
                                text = "No major curated trains listed yet at ${platformStation.code}. Live station board activates when an authorized rail feed is connected — you can still check into ${platformStation.code} Platform $selectedPlatformNumber below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            trainsAtSelectedPlatformStation.take(5).forEach { tr ->
                                val orderedStops = IndianRailCatalog.stopsWithDayOffsets(tr)
                                val stop = orderedStops.firstOrNull { it.stationCode.equals(platformStation.code, ignoreCase = true) }
                                val timing = if (stop != null) {
                                    IndianRailCatalog.scheduleCountdownLabel(
                                        scheduledArrivalIst = stop.scheduledArrivalIst,
                                        scheduledDepartureIst = stop.scheduledDepartureIst,
                                        dayOffset = stop.dayOffset
                                    )
                                } else {
                                    "Scheduled"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${tr.number} • ${tr.name}",
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = timing,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AssistChip(
                                        onClick = {
                                            selectedTrain = tr
                                            boardingCode = platformStation.code
                                            val bIdx = tr.stops.indexOfFirst { it.stationCode == platformStation.code }
                                            if (bIdx in 0 until tr.stops.lastIndex) {
                                                destinationCode = tr.stops.last().stationCode
                                            }
                                            modeTab = 0
                                        },
                                        label = { Text("Select") }
                                    )
                                }
                            }
                            Text(
                                text = "Timetable reference • Live running status shows LIVE STATUS UNAVAILABLE when offline.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify GPS")
                    }
                    OutlinedButton(
                        onClick = { showMap = !showMap },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (showMap) "Hide Map" else "Station Map")
                    }
                }

                if (proximityResult != null) {
                    Text(
                        text = if (proximityResult.isWithinStationPerimeter) {
                            "GPS verified near ${proximityResult.stationCode} (${proximityResult.distanceMeters.toInt()}m)"
                        } else {
                            "GPS distance from ${proximityResult.stationCode}: ${(proximityResult.distanceMeters / 1000).toInt()} km"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (showMap) {
                    StationMapExplorer(
                        stations = filteredStations,
                        selectedStation = platformStation,
                        proximityResult = proximityResult,
                        onSelectStation = { station ->
                            platformStation = station
                            selectedPlatformNumber = station.platforms.firstOrNull() ?: "1"
                        },
                        onRequestGpsCheckIn = {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION
                                )
                            )
                        }
                    )
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Button(
                    onClick = {
                        onCompletePlatformCheckIn(
                            platformStation.code,
                            platformStation.name,
                            selectedPlatformNumber
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("complete_platform_checkin_button")
                ) {
                    Icon(Icons.Default.Train, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Confirm ${platformStation.code} • Platform $selectedPlatformNumber")
                }

                if (onCompleteStationWideCheckIn != null) {
                    OutlinedButton(
                        onClick = {
                            onCompleteStationWideCheckIn(
                                platformStation.code,
                                platformStation.name
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("complete_station_wide_checkin_button")
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Join ${platformStation.code} Station-Wide Concourse Only")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TrainChoiceCard(
    train: Train,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val firstStop = train.stops.firstOrNull()
    val lastStop = train.stops.lastOrNull()
    val routeLine = if (firstStop != null && lastStop != null) {
        "${firstStop.stationCode} (${firstStop.scheduledDepartureIst}) → ${lastStop.stationCode} (${lastStop.scheduledArrivalIst}) • ${train.stops.size} stops"
    } else {
        train.directionLabel
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("train_card_${train.number}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = train.number,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${train.trainType} • ${train.directionLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = train.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = routeLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selected train",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
