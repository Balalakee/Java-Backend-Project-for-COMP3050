package com.questshaper.game.service;

import com.questshaper.game.model.Account;
import com.questshaper.game.model.Player;
import com.questshaper.game.model.tiles.Tile;
import com.questshaper.game.model.tiles.TileType;
import com.questshaper.game.server.Metrics;
import com.questshaper.game.util.JsonUtil;
import com.questshaper.game.util.EnvUserLoader;

import java.io.IOException;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public class GameService {

    private static final Logger LOG = Logger.getLogger(GameService.class.getName());

    private static final int VIEW_SIZE = 11;
    private static final int VIEW_RADIUS = VIEW_SIZE / 2;

    private final MapService mapService;

    // username -> account loaded from GAME_USERS
    private final Map<String, Account> accounts = new LinkedHashMap<>();

    // session token -> player
    private final Map<String, Player> sessions = new LinkedHashMap<>();

    // session token -> last real activity time
    private final Map<String, Long> sessionActivityTimes = new LinkedHashMap<>();

    private static final long SESSION_TIMEOUT_MS = 30L * 1000;

    public GameService() throws IOException {
        this.mapService = new MapService();

        this.accounts.putAll(EnvUserLoader.loadUsers());

        LOG.log(Level.INFO, "Loaded {0} account(s) from GAME_USERS", accounts.size());
    }

    public MapService getMapService() {
        return mapService;
    }

    public static boolean isValidPlayerName(String name) {
        return name != null && name.matches("[A-Za-z-]+");
    }

    public synchronized String login(String name, String encpswrd) {
        cleanupExpiredSessions();
        if (!isValidPlayerName(name) || encpswrd == null || encpswrd.isBlank()) {
            return null;
        }

        Account account = accounts.get(name);

        if (account == null) {
            return null;
        }

        if (!account.getEncryptedPassword().equals(encpswrd)) {
            return null;
        }

        // Do not allow same account online twice.
        if (sessions.containsValue(account.getPlayer())) {
            return null;
        }

        String token = UUID.randomUUID().toString().replace("-", "");

        sessions.put(token, account.getPlayer());
        sessionActivityTimes.put(token, System.currentTimeMillis());
        Metrics.ACTIVE_PLAYERS.set(sessions.size());

        LOG.log(Level.INFO, "LOGIN success: {0} avatar={1}", new Object[] { name, account.getPlayer().getAvatar() });

        return token;
    }

    public synchronized boolean logout(String token) {

        if (token == null || token.isBlank()) {
            return false;
        }

        Player removed = sessions.remove(token);
        sessionActivityTimes.remove(token);

        if (removed != null) {
            Metrics.ACTIVE_PLAYERS.set(sessions.size());
            LOG.log(Level.INFO, "LOGOUT success: {0}", removed.getUsername());
        }

        return removed != null;
    }

    public synchronized Player getPlayer(String token) {
        return getPlayer(token, true);
    }

    public synchronized Player getPlayerWithoutRefreshing(String token) {
        return getPlayer(token, false);
    }

    private synchronized Player getPlayer(String token, boolean refreshActivity) {
        if (token == null) {
            return null;
        }

        Player player = sessions.get(token);

        if (player == null) {
            sessionActivityTimes.remove(token);
            return null;
        }

        Long lastActivity = sessionActivityTimes.get(token);

        if (lastActivity == null || isSessionExpired(lastActivity)) {
            sessions.remove(token);
            sessionActivityTimes.remove(token);

            LOG.log(Level.INFO, "SESSION expired for token: {0}", token);

            return null;
        }

        if (refreshActivity) {
            sessionActivityTimes.put(token, System.currentTimeMillis());
        }

        return player;
    }

    private boolean isSessionExpired(long lastActivity) {
        return System.currentTimeMillis() - lastActivity > SESSION_TIMEOUT_MS;
    }

    public synchronized boolean move(Player player, int dy, int dx) {
        if (player == null) {
            return false;
        }

        if (!isValidRelativeStep(dy, dx)) {
            return false;
        }

        if (dy == 0 && dx == 0) {
            return true;
        }

        int newY = player.getY() + dy;
        int newX = mapService.wrapX(player.getX() + dx);

        if (mapService.isBlocked(newY, newX)) {
            return false;
        }

        if (isPlayerAt(newY, newX, player)) {
            return false;
        }

        player.setPosition(newY, newX);

        return true;
    }

    public synchronized String infoJson(Player player) {
        if (player == null) {
            return null;
        }

        // Server is the source of truth on player position and all other info.
        // This also resyncs the client if it moved before login/logout.
        int y = player.getY();
        int x = player.getX();

        int top = y - VIEW_RADIUS;

        int left = x - VIEW_RADIUS;

        int bottom = y + VIEW_RADIUS;

        int right = x + VIEW_RADIUS;

        String[][] info = buildInfoWindow(y, x);

        StringBuilder json = new StringBuilder();

        json.append("{");
        json.append("\"y\":").append(y).append(",");
        json.append("\"x\":").append(x).append(",");
        json.append("\"top\":").append(top).append(",");
        json.append("\"left\":").append(left).append(",");
        json.append("\"bottom\":").append(bottom).append(",");
        json.append("\"right\":").append(right).append(",");
        json.append("\"info\":[");

        for (int row = 0; row < info.length; row++) {

            json.append("[");

            for (int col = 0; col < info[row].length; col++) {
                json.append(JsonUtil.quote(info[row][col]));

                if (col < info[row].length - 1) {
                    json.append(",");
                }
            }

            json.append("]");

            if (row < info.length - 1) {
                json.append(",");
            }
        }

        json.append("]}");

        return json.toString();
    }

    public synchronized boolean take(Player player) {
        if (player == null) {
            return false;
        }

        Tile item = mapService.getItem(player.getY(), player.getX());

        if (item == null || !isMovableItem(item.getType())) {
            return false;
        }

        TileType previous = player.takeItem(item.getType());

        mapService.removeItem(player.getY(), player.getX());

        if (previous != null) {
            mapService.placeItem(player.getY(), player.getX(), previous);
        }
        return true;
    }

    public synchronized boolean place(Player player) {
        if (player == null) {
            return false;
        }

        TileType item = player.itemToPlace();

        if (item == null) {
            return false;
        }

        if (!mapService.placeItem(player.getY(), player.getX(), item)) {
            return false;
        }

        player.removeItem(item);

        return true;
    }

    public synchronized boolean use(Player player, int dy, int dx) {

        if (player == null) {
            return false;
        }

        if (!isValidRelativeStep(dy, dx)) {
            return false;
        }

        int y = player.getY() + dy;

        int x = mapService.wrapX(player.getX() + dx);

        if (!mapService.isYInBounds(y)) {
            return false;
        }

        return mapService.toggleDoor(y, x);
    }

    public synchronized boolean isBlockingForTests(int y, int x) {
        return mapService.isBlocked(y, x);
    }

    private String[][] buildInfoWindow(int centerY, int centerX) {
        cleanupExpiredSessions();
        String[][] window = mapService.getWindow(centerY, centerX, VIEW_SIZE);
        int top = centerY - VIEW_RADIUS;
        int left = centerX - VIEW_RADIUS;

        for (Player p : sessions.values()) {
            int relY = p.getY() - top;
            int relX = p.getX() - left;

            while (relX < 0) {
                relX += mapService.getWidth();
            }

            while (relX >= mapService.getWidth()) {
                relX -= mapService.getWidth();
            }

            if (relY >= 0 && relY < VIEW_SIZE && relX >= 0 && relX < VIEW_SIZE) {
                String tile = window[relY][relX];

                if (tile == null || tile.isBlank()) {
                    tile = "g";
                }

                window[relY][relX] = tile.replaceAll("\\d", "") + p.getAvatar();
            }
        }

        return window;
    }

    private boolean isPlayerAt(int y, int x, Player excluded) {
        for (Player p : sessions.values()) {
            if (p == excluded) {
                continue;
            }

            if (p.getY() == y && p.getX() == x) {
                return true;
            }
        }

        return false;
    }

    private boolean isMovableItem(TileType type) {
        return switch (type) {
            case AXE, CYAN_POTION, HEART_POTION, KEY -> true;
            default -> false;
        };
    }

    private boolean isValidRelativeStep(int dy, int dx) {
        return Math.abs(dy) <= 1 && Math.abs(dx) <= 1 && Math.abs(dy) + Math.abs(dx) <= 1;
    }

    private void cleanupExpiredSessions() {
        sessionActivityTimes.entrySet().removeIf(entry -> {
            String token = entry.getKey();
            Long lastActivity = entry.getValue();

            if (lastActivity == null || isSessionExpired(lastActivity)) {
                sessions.remove(token);
                LOG.log(Level.INFO, "SESSION expired and removed: {0}", token);
                return true;
            }

            return false;
        });
        Metrics.ACTIVE_PLAYERS.set(sessions.size());
    }
}