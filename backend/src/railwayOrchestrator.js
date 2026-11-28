const { STATIONS, TRAINS } = require("./railCatalogRef");

/**
 * Centralized Railway Telemetry Orchestrator:
 * - Single-flight request coalescing (`inFlight` Map keyed by trainRunId / stationCode)
 * - Source-specific tiered TTLs (90s running status, 180s station board/PF, 24h static timetable)
 * - Bounded exponential backoff retry on transient 429/5xx upstream responses
 * - Circuit breaker (CLOSED -> OPEN -> HALF_OPEN)
 * - Graceful stale-while-error downgrade to STALE (explicit provenance, never labeled LIVE)
 */
class RailwayOrchestrator {
  constructor({
    adapter,
    clock = () => Date.now(),
    statusTtlMs = 90_000,
    stationBoardTtlMs = 180_000,
    timetableTtlMs = 24 * 3600_000,
    circuitFailureThreshold = 3,
    circuitCooldownMs = 30_000,
    maxRetries = 2,
    baseRetryDelayMs = 40
  }) {
    this.adapter = adapter;
    this.clock = clock;
    this.statusTtlMs = statusTtlMs;
    this.stationBoardTtlMs = stationBoardTtlMs;
    this.timetableTtlMs = timetableTtlMs;
    this.circuitFailureThreshold = circuitFailureThreshold;
    this.circuitCooldownMs = circuitCooldownMs;
    this.maxRetries = maxRetries;
    this.baseRetryDelayMs = baseRetryDelayMs;

    this.cache = new Map();
    this.inFlight = new Map();
    this.circuit = {
      state: "CLOSED",
      consecutiveFailures: 0,
      openedAtMs: 0
    };
    this.stats = {
      cacheHits: 0,
      cacheMisses: 0,
      coalescedHits: 0,
      upstreamCalls: 0,
      upstreamErrors: 0,
      staleServes: 0
    };
  }

  _getCircuitState() {
    if (this.circuit.state === "OPEN") {
      if (this.clock() - this.circuit.openedAtMs >= this.circuitCooldownMs) {
        this.circuit.state = "HALF_OPEN";
      }
    }
    return this.circuit.state;
  }

  _recordSuccess() {
    this.circuit.state = "CLOSED";
    this.circuit.consecutiveFailures = 0;
  }

  _recordFailure() {
    this.circuit.consecutiveFailures += 1;
    if (this.circuit.consecutiveFailures >= this.circuitFailureThreshold) {
      this.circuit.state = "OPEN";
      this.circuit.openedAtMs = this.clock();
    }
  }

  async _withRetry(fn) {
    let attempt = 0;
    let lastErr;
    while (attempt <= this.maxRetries) {
      try {
        this.stats.upstreamCalls += 1;
        const result = await fn();
        this._recordSuccess();
        return result;
      } catch (err) {
        lastErr = err;
        this.stats.upstreamErrors += 1;
        const retryable = err?.retryable !== false && err?.statusCode !== 400 && err?.statusCode !== 401 && err?.statusCode !== 403 && err?.statusCode !== 404;
        if (!retryable || attempt >= this.maxRetries) {
          this._recordFailure();
          throw err;
        }
        const jitter = Math.floor(Math.random() * 15);
        const waitMs = this.baseRetryDelayMs * Math.pow(2, attempt) + jitter;
        await new Promise((r) => setTimeout(r, waitMs));
        attempt += 1;
      }
    }
    throw lastErr;
  }

  async _coalescedFetch({ cacheKey, ttlMs, fetcher, staleMapper, unavailableMapper }) {
    const now = this.clock();
    const cached = this.cache.get(cacheKey);
    if (cached && cached.expiresAtMs > now) {
      this.stats.cacheHits += 1;
      return cached.value;
    }

    if (this.inFlight.has(cacheKey)) {
      this.stats.coalescedHits += 1;
      return this.inFlight.get(cacheKey);
    }

    this.stats.cacheMisses += 1;
    const circuitState = this._getCircuitState();
    if (circuitState === "OPEN") {
      if (cached) {
        this.stats.staleServes += 1;
        return staleMapper(cached.value, "Circuit breaker open — serving stale cached snapshot");
      }
      return unavailableMapper("Live railway provider temporarily circuit-broken");
    }

    const promise = (async () => {
      try {
        const fresh = await this._withRetry(fetcher);
        const expiresAtMs = this.clock() + ttlMs;
        this.cache.set(cacheKey, { value: fresh, expiresAtMs, updatedAtMs: this.clock() });
        return fresh;
      } catch (err) {
        if (cached) {
          this.stats.staleServes += 1;
          return staleMapper(cached.value, `Upstream temporarily unavailable (${err.message})`);
        }
        return unavailableMapper(err.message || "Upstream railway provider unavailable");
      } finally {
        this.inFlight.delete(cacheKey);
      }
    })();

    this.inFlight.set(cacheKey, promise);
    return promise;
  }

  async getTrainRunningStatus(trainRunId) {
    const nowIso = () => new Date(this.clock()).toISOString();
    const m = /^TRN_([a-zA-Z0-9]+)_(\d{4}-\d{2}-\d{2})_/.exec(String(trainRunId || ""));
    const trainId = m ? m[1] : String(trainRunId || "");
    const serviceDate = m ? m[2] : "";

    return this._coalescedFetch({
      cacheKey: `run_status:${trainRunId}`,
      ttlMs: this.statusTtlMs,
      fetcher: () => this.adapter.fetchTrainRunningStatus(trainRunId),
      staleMapper: (prev, reason) => ({
        ...prev,
        status: "STALE",
        data_classification: "STALE_CACHE",
        confidence_label: "Stale Cached Snapshot",
        summary: `STALE CACHE (${reason}) • ${prev.summary}`,
        last_updated_at: nowIso()
      }),
      unavailableMapper: (reason) => ({
        train_run_id: trainRunId,
        train_id: trainId,
        service_date: serviceDate,
        current_station_code: null,
        next_station_code: null,
        destination_code: null,
        delay_minutes: null,
        summary: `LIVE STATUS UNAVAILABLE • ${reason}`,
        source: this.adapter.providerName || "Railway Orchestrator",
        observed_at: nowIso(),
        last_updated_at: nowIso(),
        expires_at: nowIso(),
        status: "UNAVAILABLE",
        data_classification: "UNAVAILABLE",
        provider_trip_id: "",
        is_verified_arrival: false,
        is_cancelled: false,
        is_diverted: false,
        confidence_label: "Unavailable"
      })
    });
  }

  async getPlatformAssignment(stationId, trainId, serviceDate) {
    const code = String(stationId || "").trim().toUpperCase();
    const nowIso = () => new Date(this.clock()).toISOString();
    return this._coalescedFetch({
      cacheKey: `pf:${code}:${trainId}:${serviceDate}`,
      ttlMs: this.stationBoardTtlMs,
      fetcher: () => this.adapter.fetchPlatformAssignment(code, trainId, serviceDate),
      staleMapper: (prev, reason) => ({
        ...prev,
        status: "STALE",
        data_classification: "STALE_CACHE",
        confidence_label: "Stale Cached Platform",
        summary: `STALE PLATFORM CACHE (${reason}) • Last observed PF ${prev.platform || "?"}`,
        last_updated_at: nowIso()
      }),
      unavailableMapper: (reason) => ({
        station_id: code,
        train_id: trainId,
        train_run_id: `TRN_${trainId}_${serviceDate}_UP`,
        service_date: serviceDate,
        platform: null,
        delay_minutes: null,
        summary: `PLATFORM UNCONFIRMED • ${reason}`,
        source: this.adapter.providerName || "Railway Orchestrator",
        observed_at: nowIso(),
        last_updated_at: nowIso(),
        expires_at: nowIso(),
        status: "UNAVAILABLE",
        data_classification: "UNAVAILABLE",
        provider_trip_id: "",
        confidence_label: "Unconfirmed"
      })
    });
  }

  async getStationBoard(stationCode, serviceDate) {
    const code = String(stationCode || "").trim().toUpperCase();
    const nowIso = () => new Date(this.clock()).toISOString();
    return this._coalescedFetch({
      cacheKey: `board:${code}:${serviceDate}`,
      ttlMs: this.stationBoardTtlMs,
      fetcher: () => this.adapter.fetchStationBoard(code, serviceDate),
      staleMapper: (prevRows) =>
        (Array.isArray(prevRows) ? prevRows : []).map((row) => ({
          ...row,
          status: "STALE",
          data_classification: "STALE_CACHE",
          last_updated_at: nowIso()
        })),
      unavailableMapper: () => []
    });
  }

  async getStations(query) {
    const q = String(query || "").trim().toLowerCase();
    if (!q) return STATIONS;
    return STATIONS.filter(
      (s) =>
        s.code.toLowerCase().includes(q) ||
        s.name.toLowerCase().includes(q) ||
        s.city.toLowerCase().includes(q)
    );
  }

  async getTrainStops(trainId) {
    return this._coalescedFetch({
      cacheKey: `stops:${trainId}`,
      ttlMs: this.timetableTtlMs,
      fetcher: async () => {
        const tr = TRAINS.find((t) => t.id === trainId || t.number === trainId);
        return tr ? tr.stops : [];
      },
      staleMapper: (prev) => prev,
      unavailableMapper: () => []
    });
  }

  async getActiveRuns(trainId) {
    return this._coalescedFetch({
      cacheKey: `runs:${trainId || "ALL"}`,
      ttlMs: this.statusTtlMs,
      fetcher: () => this.adapter.fetchActiveRuns(trainId || null),
      staleMapper: (prev) => prev,
      unavailableMapper: () => []
    });
  }

  getMetrics() {
    return {
      circuitState: this._getCircuitState(),
      consecutiveFailures: this.circuit.consecutiveFailures,
      cacheSize: this.cache.size,
      inFlightSize: this.inFlight.size,
      ...this.stats
    };
  }
}

module.exports = { RailwayOrchestrator };
