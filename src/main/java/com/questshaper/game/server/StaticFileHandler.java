package com.questshaper.game.server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.*;
import java.nio.file.*;

public class StaticFileHandler implements HttpHandler {
    private String defaultPath;
    private String basePath;

    public StaticFileHandler(String defaultPath) {
        this(defaultPath, System.getProperty("static.file.base", "/app/public"));
    }

    public StaticFileHandler(String defaultPath, String basePath) {
        this.defaultPath = defaultPath;
        this.basePath = basePath;
    }

    public StaticFileHandler() {
        this("/index.html", System.getProperty("static.file.base", "/app/public"));
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        if (path.equals("/"))
            path = defaultPath;

        File file = new File(basePath + path);
        if (!file.exists()) {
            String response = "404 Not Found";
            exchange.sendResponseHeaders(404, response.length());
            exchange.getResponseBody().write(response.getBytes());
            exchange.getResponseBody().close();
            return;
        }

        String contentType = "text/plain";
        if (path.endsWith(".html"))
            contentType = "text/html";
        else if (path.endsWith(".js"))
            contentType = "application/javascript";
        else if (path.endsWith(".css"))
            contentType = "text/css";
        else if (path.endsWith(".png"))
            contentType = "image/png";

        byte[] bytes = Files.readAllBytes(file.toPath());
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.getResponseBody().close();

    }
}