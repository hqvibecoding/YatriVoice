/**
 * Curated offline Indian Railways reference subset used ONLY when no live
 * commercial API subscription key is configured on the server.
 * Explicitly classified as SCHEDULED_TIMETABLE and never labeled as LIVE telemetry.
 */

const STATIONS = [
  { id: "SBC", code: "SBC", name: "KSR Bengaluru City Jn", city: "Bengaluru", latitude: 12.9781, longitude: 77.5697, platforms: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10"] },
  { id: "YPR", code: "YPR", name: "Yesvantpur Jn", city: "Bengaluru", latitude: 13.0238, longitude: 77.5504, platforms: ["1", "2", "3", "4", "5", "6"] },
  { id: "SMVB", code: "SMVB", name: "Sir M. Visvesvaraya Terminal", city: "Bengaluru", latitude: 12.9992, longitude: 77.6512, platforms: ["1", "2", "3", "4", "5", "6", "7"] },
  { id: "MMCT", code: "MMCT", name: "Mumbai Central", city: "Mumbai", latitude: 18.9696, longitude: 72.8193, platforms: ["1", "2", "3", "4", "5"] },
  { id: "CSMT", code: "CSMT", name: "Chhatrapati Shivaji Maharaj Terminus", city: "Mumbai", latitude: 18.9398, longitude: 72.8355, platforms: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10"] },
  { id: "NDLS", code: "NDLS", name: "New Delhi", city: "New Delhi", latitude: 28.6429, longitude: 77.2191, platforms: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15", "16"] },
  { id: "MAS", code: "MAS", name: "Puratchi Thalaivar Dr. MGR Chennai Central", city: "Chennai", latitude: 13.0827, longitude: 80.2750, platforms: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12"] },
  { id: "HWH", code: "HWH", name: "Howrah Jn", city: "Kolkata", latitude: 22.5839, longitude: 88.3426, platforms: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12", "13", "14", "15"] },
  { id: "SC", code: "SC", name: "Secunderabad Jn", city: "Hyderabad", latitude: 17.4344, longitude: 78.5013, platforms: ["1", "2", "3", "4", "5", "6", "7", "8", "9", "10"] },
  { id: "PUNE", code: "PUNE", name: "Pune Jn", city: "Pune", latitude: 18.5289, longitude: 73.8744, platforms: ["1", "2", "3", "4", "5", "6"] }
];

const TRAINS = [
  {
    id: "12951",
    number: "12951",
    name: "Mumbai Central - New Delhi Tejas Rajdhani Express",
    train_type: "Rajdhani",
    direction_code: "UP",
    direction_label: "UP (MMCT -> NDLS)",
    stops: [
      { train_id: "12951", station_id: "MMCT", station_name: "Mumbai Central", stop_sequence: 1, arrival_ist: "--", departure_ist: "17:00 IST", day_offset: 0 },
      { train_id: "12951", station_id: "ST", station_name: "Surat", stop_sequence: 2, arrival_ist: "19:43 IST", departure_ist: "19:48 IST", day_offset: 0 },
      { train_id: "12951", station_id: "BRC", station_name: "Vadodara Jn", stop_sequence: 3, arrival_ist: "21:06 IST", departure_ist: "21:16 IST", day_offset: 0 },
      { train_id: "12951", station_id: "KOTA", station_name: "Kota Jn", stop_sequence: 4, arrival_ist: "03:15 IST", departure_ist: "03:25 IST", day_offset: 1 },
      { train_id: "12951", station_id: "NDLS", station_name: "New Delhi", stop_sequence: 5, arrival_ist: "08:32 IST", departure_ist: "--", day_offset: 1 }
    ]
  },
  {
    id: "12627",
    number: "12627",
    name: "Karnataka Express",
    train_type: "Superfast",
    direction_code: "UP",
    direction_label: "UP (SBC -> NDLS)",
    stops: [
      { train_id: "12627", station_id: "SBC", station_name: "KSR Bengaluru City Jn", stop_sequence: 1, arrival_ist: "--", departure_ist: "19:20 IST", day_offset: 0 },
      { train_id: "12627", station_id: "SC", station_name: "Secunderabad Jn", stop_sequence: 2, arrival_ist: "05:30 IST", departure_ist: "05:40 IST", day_offset: 1 },
      { train_id: "12627", station_id: "NGP", station_name: "Nagpur Jn", stop_sequence: 3, arrival_ist: "14:15 IST", departure_ist: "14:25 IST", day_offset: 1 },
      { train_id: "12627", station_id: "BPL", station_name: "Bhopal Jn", stop_sequence: 4, arrival_ist: "20:10 IST", departure_ist: "20:15 IST", day_offset: 1 },
      { train_id: "12627", station_id: "NDLS", station_name: "New Delhi", stop_sequence: 5, arrival_ist: "09:00 IST", departure_ist: "--", day_offset: 2 }
    ]
  },
  {
    id: "12002",
    number: "12002",
    name: "New Delhi - Rani Kamalapati Shatabdi Express",
    train_type: "Shatabdi",
    direction_code: "DN",
    direction_label: "DN (NDLS -> RKMP)",
    stops: [
      { train_id: "12002", station_id: "NDLS", station_name: "New Delhi", stop_sequence: 1, arrival_ist: "--", departure_ist: "06:00 IST", day_offset: 0 },
      { train_id: "12002", station_id: "AGC", station_name: "Agra Cantt", stop_sequence: 2, arrival_ist: "07:50 IST", departure_ist: "07:55 IST", day_offset: 0 },
      { train_id: "12002", station_id: "GWL", station_name: "Gwalior Jn", stop_sequence: 3, arrival_ist: "09:12 IST", departure_ist: "09:15 IST", day_offset: 0 },
      { train_id: "12002", station_id: "VGLJ", station_name: "Virangana Lakshmibai Jhansi", stop_sequence: 4, arrival_ist: "10:40 IST", departure_ist: "10:45 IST", day_offset: 0 },
      { train_id: "12002", station_id: "BPL", station_name: "Bhopal Jn", stop_sequence: 5, arrival_ist: "14:25 IST", departure_ist: "--", day_offset: 0 }
    ]
  },
  {
    id: "12301",
    number: "12301",
    name: "Howrah - New Delhi Rajdhani Express",
    train_type: "Rajdhani",
    direction_code: "UP",
    direction_label: "UP (HWH -> NDLS)",
    stops: [
      { train_id: "12301", station_id: "HWH", station_name: "Howrah Jn", stop_sequence: 1, arrival_ist: "--", departure_ist: "16:50 IST", day_offset: 0 },
      { train_id: "12301", station_id: "DHN", station_name: "Dhanbad Jn", stop_sequence: 2, arrival_ist: "19:55 IST", departure_ist: "20:00 IST", day_offset: 0 },
      { train_id: "12301", station_id: "PRYJ", station_name: "Prayagraj Jn", stop_sequence: 3, arrival_ist: "04:43 IST", departure_ist: "04:45 IST", day_offset: 1 },
      { train_id: "12301", station_id: "CNB", station_name: "Kanpur Central", stop_sequence: 4, arrival_ist: "06:48 IST", departure_ist: "06:53 IST", day_offset: 1 },
      { train_id: "12301", station_id: "NDLS", station_name: "New Delhi", stop_sequence: 5, arrival_ist: "10:05 IST", departure_ist: "--", day_offset: 1 }
    ]
  }
];

const IST_OFFSET_MS = 330 * 60 * 1000;

function istServiceDate(daysOffset = 0, nowMs = Date.now()) {
  const istNow = new Date(nowMs + IST_OFFSET_MS + daysOffset * 86400_000);
  const y = istNow.getUTCFullYear();
  const m = String(istNow.getUTCMonth() + 1).padStart(2, "0");
  const d = String(istNow.getUTCDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

function parseHhMm(label) {
  if (!label || typeof label !== "string") return null;
  const clean = label.replace("IST", "").trim();
  const m = /^(\d{1,2}):(\d{2})$/.exec(clean);
  if (!m) return null;
  return { hour: Number(m[1]), minute: Number(m[2]) };
}

function stopEpochMillisIst(originServiceDate, stop, preferDeparture = true) {
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(originServiceDate || "").trim());
  if (!match) return null;
  const [, y, m, d] = match;
  const timeStr = preferDeparture
    ? (stop.departure_ist !== "--" ? stop.departure_ist : stop.arrival_ist)
    : (stop.arrival_ist !== "--" ? stop.arrival_ist : stop.departure_ist);
  const hm = parseHhMm(timeStr);
  if (!hm) return null;
  const dayOffset = Number(stop.day_offset || 0);
  const utcMs = Date.UTC(Number(y), Number(m) - 1, Number(d) + dayOffset, hm.hour, hm.minute, 0) - IST_OFFSET_MS;
  return utcMs;
}

function discoverActiveRuns(nowMs = Date.now(), filterTrainId = null) {
  const candidateDates = [-2, -1, 0, 1].map((offset) => istServiceDate(offset, nowMs));
  const today = istServiceDate(0, nowMs);
  const runs = [];

  for (const train of TRAINS) {
    if (filterTrainId && train.id !== filterTrainId && train.number !== filterTrainId) continue;
    const firstStop = train.stops[0];
    const lastStop = train.stops[train.stops.length - 1];
    for (const originDate of candidateDates) {
      const startMs = stopEpochMillisIst(originDate, firstStop, true);
      const endMs = stopEpochMillisIst(originDate, lastStop, false);
      if (startMs == null || endMs == null) continue;
      let windowState = null;
      if (originDate < today) {
        if (nowMs <= endMs) {
          windowState = "STARTED_EARLIER_RUNNING";
        }
      } else if (originDate === today) {
        if (nowMs < startMs) windowState = "DEPARTING_TODAY";
        else if (nowMs <= endMs) windowState = "STARTED_EARLIER_RUNNING";
        else windowState = "ALREADY_DEPARTED_TODAY";
      } else {
        windowState = "UPCOMING_LATER";
      }
      if (!windowState) continue;
      runs.push({
        train_run_id: `TRN_${train.id}_${originDate}_${train.direction_code}`,
        train_id: train.id,
        service_date: originDate,
        direction_code: train.direction_code,
        status: windowState
      });
    }
  }
  return runs;
}

module.exports = {
  STATIONS,
  TRAINS,
  istServiceDate,
  stopEpochMillisIst,
  discoverActiveRuns
};
