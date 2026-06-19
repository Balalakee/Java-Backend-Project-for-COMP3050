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

public class UseHandler implements HttpHandler {

    private static final String ENDPOINT = "/use";

    private final GameService game;

    public UseHandler(GameService game) {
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

            Player player = game.getPlayer(RequestUtil.extractSession(exchange, params));

            if (player == null) {
                status = 401;
                RequestUtil.sendUnauthorized(exchange);
                return;
            }

            Integer dy = RequestUtil.parseIntParam(params, "dy", 0);

            Integer dx = RequestUtil.parseIntParam(params, "dx", 0);

            if (dy == null || dx == null) {
                status = 204;
                RequestUtil.sendNoContent(exchange);
                return;
            }

            if (!game.use(player, dy, dx)) {
                status = 204;
                RequestUtil.sendNoContent(exchange);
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
