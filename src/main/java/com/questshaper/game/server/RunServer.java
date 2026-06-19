package com.questshaper.game.server;

import com.questshaper.game.server.handlers.*;
import com.questshaper.game.service.GameService;
import com.sun.net.httpserver.HttpServer;
import io.prometheus.client.hotspot.DefaultExports;

import java.net.InetSocketAddress;
import java.util.logging.Logger;

public class RunServer {

    public static void main(String[] args) throws Exception {
        DefaultExports.initialize();

        // Create game service and HTTP server
        GameService game = new GameService();
        HttpServer server = HttpServer.create(new InetSocketAddress(8000), 0);

        // Set up contexts and handlers
        server.createContext("/login", new LoginHandler(game));
        server.createContext("/logout", new LogoutHandler(game));
        server.createContext("/move", new MoveHandler(game));
        server.createContext("/info", new InfoHandler(game));
        server.createContext("/take", new TakeHandler(game));
        server.createContext("/place", new PlaceHandler(game));
        server.createContext("/use", new UseHandler(game));
        server.createContext("/metrics", new MonitorHandler());
        server.createContext("/", new StaticFileHandler());

        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(2));
        server.start();

        // Log server start
        Logger logger = Logger.getLogger(RunServer.class.getName());
        logger.info("Questshaper Server Running on Port 8000");

    }
}
