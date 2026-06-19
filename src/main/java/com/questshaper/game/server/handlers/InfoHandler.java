package com.questshaper.game.server.handlers;

import com.questshaper.game.model.Player;
import com.questshaper.game.service.GameService;
import com.questshaper.game.server.Metrics;
import com.questshaper.game.server.RequestUtil;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import io.prometheus.client.Histogram;

import java.io.IOException;
import java.util.Map;

public class InfoHandler implements HttpHandler {

    private static final String ENDPOINT = "/info";

    private final GameService game;

    public InfoHandler(GameService game) {
        this.game = game;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (RequestUtil.handleOptions(exchange, "GET"))
            return;
        RequestUtil.addCorsHeaders(exchange, "GET");

        Histogram.Timer timer = Metrics.REQUEST_LATENCY.labels(ENDPOINT).startTimer();
        Metrics.IN_PROGRESS.labels(ENDPOINT).inc();
        int status = 200;
        try {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                status = 405;
                RequestUtil.sendMethodNotAllowed(exchange);
                return;
            }

            Map<String, String> params = RequestUtil.queryToMap(exchange.getRequestURI().getQuery());

            String session = RequestUtil.extractSession(exchange, params);

            // Gets player and validates session without refreshing activity time (Only real player actions should keep sessions active)
            Player player = game.getPlayerWithoutRefreshing(session);

            if (player == null) {
                status = 401;
                RequestUtil.sendUnauthorized(exchange);
                return;
            }

            Integer y = RequestUtil.parseIntParam(params, "y", 0);

            Integer x = RequestUtil.parseIntParam(params, "x", 0);

            if (y == null || x == null) {
                status = 204;
                RequestUtil.sendNoContent(exchange);
                return;
            }

            String json = game.infoJson(player);

            if (json == null) {
                status = 204;
                RequestUtil.sendNoContent(exchange);
                return;
            }

            RequestUtil.sendJson(exchange, 200, json);
        } finally {
            timer.observeDuration();
            Metrics.IN_PROGRESS.labels(ENDPOINT).dec();
            Metrics.REQUEST_COUNT.labels(exchange.getRequestMethod(), ENDPOINT, String.valueOf(status)).inc();
        }
    }
}
