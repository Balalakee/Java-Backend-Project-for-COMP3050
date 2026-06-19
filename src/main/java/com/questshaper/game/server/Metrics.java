package com.questshaper.game.server;

import io.prometheus.client.Counter;
import io.prometheus.client.Gauge;
import io.prometheus.client.Histogram;

public final class Metrics {

    public static final Counter REQUEST_COUNT = Counter.build()
            .name("app_requests_total")
            .help("Total number of requests")
            .labelNames("method", "endpoint", "status")
            .register();

    public static final Histogram REQUEST_LATENCY = Histogram.build()
            .name("app_request_duration_seconds")
            .help("Request latency in seconds")
            .labelNames("endpoint")
            .buckets(0.05, 0.1, 0.2, 0.3, 0.5, 0.75, 1.0, 1.2, 1.4, 1.6, 1.8, 2.0, 2.5, 5.0)
            .register();

    public static final Gauge IN_PROGRESS = Gauge.build()
            .name("app_requests_in_progress")
            .help("Number of requests currently being processed")
            .labelNames("endpoint")
            .register();

    public static final Gauge ACTIVE_PLAYERS = Gauge.build()
            .name("app_active_players")
            .help("Number of players currently logged in")
            .register();

    private Metrics() {}
}
