package com.questshaper.game.server.handlers;

import com.questshaper.game.service.GameService;
import com.questshaper.game.server.Metrics;
import com.questshaper.game.server.RequestUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import io.prometheus.client.Histogram;

import java.io.IOException;
import java.util.Map;

public class LogoutHandler implements HttpHandler {

    private static final String ENDPOINT = "/logout";

    private final GameService game;

    public LogoutHandler(GameService game) {
        this.game = game;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (RequestUtil.handleOptions(exchange, "GET, POST"))
            return;
        RequestUtil.addCorsHeaders(exchange, "GET, POST");

        Histogram.Timer timer = Metrics.REQUEST_LATENCY.labels(ENDPOINT).startTimer();
        Metrics.IN_PROGRESS.labels(ENDPOINT).inc();
        int status = 200;
        try {
            String method = exchange.getRequestMethod();

            if (!"GET".equalsIgnoreCase(method) && !"POST".equalsIgnoreCase(method)) {
                status = 405;
                RequestUtil.sendMethodNotAllowed(exchange);
                return;
            }

            Map<String, String> params = RequestUtil.queryToMap(exchange.getRequestURI().getQuery());

            String session = RequestUtil.extractSession(exchange, params);

            if (!game.logout(session)) {
                status = 401;
                RequestUtil.sendUnauthorized(exchange);
                return;
            }

            RequestUtil.sendText(exchange, 200, "");
        } finally {
            timer.observeDuration();
            Metrics.IN_PROGRESS.labels(ENDPOINT).dec();
            Metrics.REQUEST_COUNT.labels(exchange.getRequestMethod(), ENDPOINT, String.valueOf(status)).inc();
        }
    }
}
