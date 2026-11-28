const { TRAINS, discoverActiveRuns } = require("./railCatalogRef");

const VALID_STATES = new Set([
  "LIVE",
  "STALE",
  "SCHEDULED_ONLY",
  "UNCONFIRMED",
  "UNAVAILABLE",
  "CANCELLED",
  "DIVERTED",
  "COMPLETED"
]);

function normalizeState(raw) {
  const up = String(raw || "").trim().toUpperCase();
  return VALID_STATES.has(up) ? up : "UNCONFIRMED";
}

function parseTrainRunId(trainRunId) {
  const m = /^TRN_([a-zA-Z0-9]+)_(\d{4}-\d{2}-\d{2})_([A-Z]+)$/.exec(String(trainRunId || ""));
  if (!m) {
    return { trainId: String(trainRunId || ""), serviceDate: new Date().toISOString().slice(0, 10), directionCode: "UP" };
  }
  return { trainId: m[1], serviceDate: m[2], directionCode: m[3] };
}

class UpstreamHttpError extends Error {
  constructor(statusCode, message, retryable = false) {
    super(message);
    this.name = "UpstreamHttpError";
    this.statusCode = statusCode;
    this.retryable = retryable;
  }
}

/**
 * Unconfigured fallback adapter when no commercial CRIS/NTES/IRCTC API key is provisioned.
 * Strictly returns SCHEDULED_ONLY (where static schedule is known) or UNAVAILABLE (for live status/PF)
 * without ever synthesizing fake delays, live positions, or platform allocations.
 */
class UnconfiguredRailAdapter {
  constructor(clock = () => Date.now()) {
    this.clock = clock;
    this.providerName = "Unconfigured (Curated Static Reference Only)";
  }

  async fetchTrainRunningStatus(trainRunId) {
    const now = this.clock();
    const { trainId, serviceDate } = parseTrainRunId(trainRunId);
    const train = TRAINS.find((t) => t.id === trainId || t.number === trainId);
    const nowIso = new Date(now).toISOString();
    const expiresIso = new Date(now + 24 * 3600_000).toISOString();
    if (!train) {
      return {
        train_run_id: trainRunId,
        train_id: trainId,
        service_date: serviceDate,
        current_station_code: null,
        next_station_code: null,
        destination_code: null,
        delay_minutes: null,
        summary: "LIVE STATUS UNAVAILABLE • Configure RAIL_API_KEY on backend for licensed NTES/IRCTC feed",
        source: this.providerName,
        observed_at: nowIso,
        last_updated_at: nowIso,
        expires_at: expiresIso,
        status: "UNAVAILABLE",
        data_classification: "UNAVAILABLE",
        provider_trip_id: "",
        is_verified_arrival: false,
        is_cancelled: false,
        is_diverted: false,
        confidence_label: "Unavailable (No Rail API Key)"
      };
    }
    const first = train.stops[0];
    const last = train.stops[train.stops.length - 1];
    return {
      train_run_id: trainRunId,
      train_id: train.id,
      service_date: serviceDate,
      current_station_code: null,
      next_station_code: null,
      destination_code: last.station_id,
      delay_minutes: null,
      summary: `SCHEDULED TIMETABLE ONLY • ${first.station_id} (${first.departure_ist}) -> ${last.station_id} (${last.arrival_ist})`,
      source: this.providerName,
      observed_at: nowIso,
      last_updated_at: nowIso,
      expires_at: expiresIso,
      status: "SCHEDULED_ONLY",
      data_classification: "SCHEDULED_TIMETABLE",
      provider_trip_id: "",
      is_verified_arrival: false,
      is_cancelled: false,
      is_diverted: false,
      confidence_label: "Static Timetable Only"
    };
  }

  async fetchPlatformAssignment(stationCode, trainId, serviceDate) {
    const now = this.clock();
    const nowIso = new Date(now).toISOString();
    const normalizedStation = String(stationCode || "").trim().toUpperCase();
    return {
      station_id: normalizedStation,
      train_id: trainId,
      train_run_id: `TRN_${trainId}_${serviceDate}_UP`,
      service_date: serviceDate,
      platform: null,
      delay_minutes: null,
      summary: "PLATFORM UNCONFIRMED • Configure authorized NTES/CRIS/IRCTC API key on backend",
      source: this.providerName,
      observed_at: nowIso,
      last_updated_at: nowIso,
      expires_at: nowIso,
      status: "UNAVAILABLE",
      data_classification: "UNAVAILABLE",
      provider_trip_id: "",
      confidence_label: "Unconfirmed"
    };
  }

  async fetchStationBoard(stationCode, serviceDate) {
    const now = this.clock();
    const nowIso = new Date(now).toISOString();
    const expiresIso = new Date(now + 24 * 3600_000).toISOString();
    const normalized = String(stationCode || "").trim().toUpperCase();
    const rows = [];
    for (const train of TRAINS) {
      const stop = train.stops.find((s) => s.station_id === normalized);
      if (!stop) continue;
      rows.push({
        station_code: normalized,
        train_id: train.id,
        train_name: train.name,
        expected_platform: null,
        delay_minutes: null,
        source: this.providerName,
        observed_at: nowIso,
        last_updated_at: nowIso,
        expires_at: expiresIso,
        status: "SCHEDULED_ONLY",
        data_classification: "SCHEDULED_TIMETABLE",
        scheduled_arrival_ist: stop.arrival_ist,
        scheduled_departure_ist: stop.departure_ist,
        day_offset: stop.day_offset || 0
      });
    }
    return rows;
  }

  async fetchActiveRuns(trainId) {
    return discoverActiveRuns(this.clock(), trainId);
  }
}

/**
 * RapidAPI IRCTC Partner REST Adapter (`irctc1.p.rapidapi.com`).
 * Maps RapidAPI endpoints strictly with timeouts and schema normalization.
 */
class RapidApiIrctcAdapter {
  constructor({ apiKey, apiHost = "irctc1.p.rapidapi.com", baseUrl = "https://irctc1.p.rapidapi.com", fetchImpl = fetch, clock = () => Date.now() }) {
    this.apiKey = apiKey;
    this.apiHost = apiHost;
    this.baseUrl = baseUrl.replace(/\/+$/, "");
    this.fetch = fetchImpl;
    this.clock = clock;
    this.providerName = `RapidAPI IRCTC (${this.apiHost})`;
  }

  async _getJson(pathAndQuery) {
    const res = await this.fetch(`${this.baseUrl}${pathAndQuery}`, {
      method: "GET",
      headers: {
        "X-RapidAPI-Key": this.apiKey,
        "X-RapidAPI-Host": this.apiHost,
        "Accept": "application/json"
      },
      signal: AbortSignal.timeout(7500)
    });
    if (res.status === 429 || res.status >= 500) {
      throw new UpstreamHttpError(res.status, `Upstream HTTP ${res.status}`, true);
    }
    if (!res.ok) {
      throw new UpstreamHttpError(res.status, `Upstream HTTP ${res.status}`, false);
    }
    return res.json();
  }

  async fetchTrainRunningStatus(trainRunId) {
    const now = this.clock();
    const { trainId, serviceDate } = parseTrainRunId(trainRunId);
    const todayStr = new Date(now + 330 * 60_000).toISOString().slice(0, 10);
    const diffDays = Math.max(0, Math.min(4, Math.round((Date.parse(todayStr) - Date.parse(serviceDate)) / 86400_000)));
    const json = await this._getJson(`/api/v1/liveTrainStatus?trainNo=${encodeURIComponent(trainId)}&startDay=${diffDays}`);
    const payload = json?.data || {};
    const nowIso = new Date(now).toISOString();
    const expiresIso = new Date(now + 90_000).toISOString();

    const isCancelled = Boolean(payload.is_cancelled || payload.train_status === "CANCELLED");
    const isDiverted = Boolean(payload.is_diverted || payload.train_status === "DIVERTED");
    const isVerifiedArrival = Boolean(payload.has_arrived_destination || payload.is_destination_reached);
    const delayMin = typeof payload.delay === "number" ? payload.delay : (typeof payload.late_mins === "number" ? payload.late_mins : null);

    let status = "LIVE";
    if (isCancelled) status = "CANCELLED";
    else if (isDiverted) status = "DIVERTED";
    else if (isVerifiedArrival) status = "COMPLETED";
    else if (!payload.current_station_code && !payload.current_station_name) status = "UNCONFIRMED";

    return {
      train_run_id: trainRunId,
      train_id: trainId,
      service_date: serviceDate,
      current_station_code: payload.current_station_code || null,
      next_station_code: payload.upcoming_stations?.[0]?.station_code || null,
      destination_code: payload.destination_station_code || null,
      delay_minutes: delayMin,
      summary: payload.title || payload.current_location_info?.[0]?.label || `${trainId} live telemetry`,
      source: this.providerName,
      observed_at: payload.updated_time_iso || nowIso,
      last_updated_at: nowIso,
      expires_at: expiresIso,
      status: normalizeState(status),
      data_classification: status === "UNCONFIRMED" ? "UNAVAILABLE" : "LIVE_ACTUAL",
      provider_trip_id: String(payload.trip_id || `${trainId}_${serviceDate}`),
      is_verified_arrival: isVerifiedArrival,
      is_cancelled: isCancelled,
      is_diverted: isDiverted,
      confidence_label: status === "LIVE" || status === "COMPLETED" ? "Authorized Live Partner" : "Unconfirmed Upstream Fields"
    };
  }

  async fetchPlatformAssignment(stationCode, trainId, serviceDate) {
    const now = this.clock();
    const code = String(stationCode || "").trim().toUpperCase();
    const json = await this._getJson(`/api/v3/liveStation?fromStationCode=${encodeURIComponent(code)}&hours=4`);
    const rows = Array.isArray(json?.data) ? json.data : [];
    const match = rows.find((r) => String(r.train_number || r.train_no || "") === String(trainId));
    const nowIso = new Date(now).toISOString();
    const expiresIso = new Date(now + 180_000).toISOString();
    const pf = match?.platform_number ? String(match.platform_number).trim() : null;
    return {
      station_id: code,
      train_id: trainId,
      train_run_id: `TRN_${trainId}_${serviceDate}_UP`,
      service_date: serviceDate,
      platform: pf,
      delay_minutes: typeof match?.delay === "number" ? match.delay : null,
      summary: pf ? `Assigned PF ${pf} at ${code}` : `Platform not published yet for ${trainId} at ${code}`,
      source: this.providerName,
      observed_at: nowIso,
      last_updated_at: nowIso,
      expires_at: expiresIso,
      status: pf ? "LIVE" : "UNCONFIRMED",
      data_classification: pf ? "LIVE_ACTUAL" : "UNAVAILABLE",
      provider_trip_id: String(match?.trip_id || ""),
      confidence_label: pf ? "Authorized Partner Platform Feed" : "Unconfirmed"
    };
  }

  async fetchStationBoard(stationCode, serviceDate) {
    const now = this.clock();
    const code = String(stationCode || "").trim().toUpperCase();
    const json = await this._getJson(`/api/v3/liveStation?fromStationCode=${encodeURIComponent(code)}&hours=4`);
    const rows = Array.isArray(json?.data) ? json.data : [];
    const nowIso = new Date(now).toISOString();
    const expiresIso = new Date(now + 180_000).toISOString();
    return rows.map((row) => ({
      station_code: code,
      train_id: String(row.train_number || row.train_no || ""),
      train_name: String(row.train_name || ""),
      expected_platform: row.platform_number ? String(row.platform_number) : null,
      delay_minutes: typeof row.delay === "number" ? row.delay : null,
      source: this.providerName,
      observed_at: nowIso,
      last_updated_at: nowIso,
      expires_at: expiresIso,
      status: row.is_cancelled ? "CANCELLED" : (row.is_diverted ? "DIVERTED" : "LIVE"),
      data_classification: "LIVE_ACTUAL",
      scheduled_arrival_ist: row.sta || "--",
      scheduled_departure_ist: row.std || "--",
      day_offset: Number(row.day || 0)
    }));
  }

  async fetchActiveRuns(trainId) {
    return discoverActiveRuns(this.clock(), trainId);
  }
}

/**
 * Direct CRIS / NTES Partner REST Adapter using custom `RAIL_API_BASE_URL` + Bearer key.
 */
class NtesCrisPartnerAdapter {
  constructor({ apiKey, baseUrl, fetchImpl = fetch, clock = () => Date.now() }) {
    this.apiKey = apiKey;
    this.baseUrl = String(baseUrl || "").replace(/\/+$/, "");
    this.fetch = fetchImpl;
    this.clock = clock;
    this.providerName = "CRIS/NTES Partner Gateway";
  }

  async _getJson(pathAndQuery) {
    const res = await this.fetch(`${this.baseUrl}${pathAndQuery}`, {
      method: "GET",
      headers: {
        "Authorization": `Bearer ${this.apiKey}`,
        "x-api-key": this.apiKey,
        "Accept": "application/json"
      },
      signal: AbortSignal.timeout(7500)
    });
    if (res.status === 429 || res.status >= 500) {
      throw new UpstreamHttpError(res.status, `NTES/CRIS HTTP ${res.status}`, true);
    }
    if (!res.ok) {
      throw new UpstreamHttpError(res.status, `NTES/CRIS HTTP ${res.status}`, false);
    }
    return res.json();
  }

  async fetchTrainRunningStatus(trainRunId) {
    const raw = await this._getJson(`/trains/run/${encodeURIComponent(trainRunId)}`);
    return {
      ...raw,
      status: normalizeState(raw.status),
      data_classification: raw.data_classification || "LIVE_ACTUAL",
      source: raw.source || this.providerName
    };
  }

  async fetchPlatformAssignment(stationCode, trainId, serviceDate) {
    const raw = await this._getJson(
      `/stations/${encodeURIComponent(stationCode)}/platform?train_id=${encodeURIComponent(trainId)}&service_date=${encodeURIComponent(serviceDate)}`
    );
    return {
      ...raw,
      status: normalizeState(raw.status),
      data_classification: raw.data_classification || "LIVE_ACTUAL",
      source: raw.source || this.providerName
    };
  }

  async fetchStationBoard(stationCode, serviceDate) {
    const raw = await this._getJson(
      `/stations/${encodeURIComponent(stationCode)}/board?service_date=${encodeURIComponent(serviceDate)}`
    );
    return Array.isArray(raw) ? raw.map((item) => ({ ...item, status: normalizeState(item.status) })) : [];
  }

  async fetchActiveRuns(trainId) {
    return discoverActiveRuns(this.clock(), trainId);
  }
}

function createRailProviderAdapter(env = process.env, fetchImpl = fetch, clock = () => Date.now()) {
  const type = String(env.RAIL_PROVIDER_TYPE || "NONE").trim().toUpperCase();
  const key = String(env.RAIL_API_KEY || "").trim();
  if (!key || type === "NONE") {
    return new UnconfiguredRailAdapter(clock);
  }
  if (type === "RAPIDAPI_IRCTC") {
    return new RapidApiIrctcAdapter({
      apiKey: key,
      apiHost: env.RAIL_API_HOST || "irctc1.p.rapidapi.com",
      baseUrl: env.RAIL_API_BASE_URL || "https://irctc1.p.rapidapi.com",
      fetchImpl,
      clock
    });
  }
  if (type === "NTES_CRIS" && env.RAIL_API_BASE_URL) {
    return new NtesCrisPartnerAdapter({
      apiKey: key,
      baseUrl: env.RAIL_API_BASE_URL,
      fetchImpl,
      clock
    });
  }
  return new UnconfiguredRailAdapter(clock);
}

module.exports = {
  VALID_STATES,
  normalizeState,
  UpstreamHttpError,
  UnconfiguredRailAdapter,
  RapidApiIrctcAdapter,
  NtesCrisPartnerAdapter,
  createRailProviderAdapter
};
