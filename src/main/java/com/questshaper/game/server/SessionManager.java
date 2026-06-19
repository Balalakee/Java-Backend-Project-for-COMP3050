package com.questshaper.game.server;

import com.questshaper.game.model.Player;

import java.security.SecureRandom;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class SessionManager {

    // Session timeout duration (30 Seconds)
    private static final long SESSION_TIMEOUT_MS = 30L * 1000;
    private static final int TOKEN_LENGTH = 32;

    private static final String TOKEN_CHARS;

    // Generate a string of allowed characters for session tokens (alphanumeric)
    static {
        StringBuilder chars = new StringBuilder();

        for (char c = 'A'; c <= 'Z'; c++)
            chars.append(c);
        for (char c = 'a'; c <= 'z'; c++)
            chars.append(c);
        for (char c = '0'; c <= '9'; c++)
            chars.append(c);

        TOKEN_CHARS = chars.toString();
    }

    private final SecureRandom random = new SecureRandom();

    private final Map<String, SessionRecord> sessions = new ConcurrentHashMap<>();

    public String createSession(Player player) {
        cleanupExpiredSessions();

        String token;

        do {
            token = randomToken();
        } while (sessions.containsKey(token));

        sessions.put(token, new SessionRecord(player));

        return token;
    }

    public Player getPlayer(String token) {
        return getPlayer(token, true);
    }

    public Player getPlayerWithoutRefreshing(String token) {
        return getPlayer(token, false);
    }

    public Player getPlayer(String token, boolean refreshActivity) {
        if (token == null) {
            return null;
        }

        SessionRecord sessionRecord = sessions.get(token);

        if (sessionRecord == null) {
            return null;
        }

        if (sessionRecord.isExpired()) {
            sessions.remove(token);
            return null;
        }

        if (refreshActivity) {
            sessionRecord.refresh();
        }

        return sessionRecord.player;
    }

    public Player invalidate(String token) {
        SessionRecord sessionRecord = sessions.remove(token);

        if (sessionRecord == null) {
            return null;
        }

        return sessionRecord.player;
    }

    public boolean containsPlayer(Player player) {
        cleanupExpiredSessions();

        for (SessionRecord sessionRecord : sessions.values()) {
            if (sessionRecord.player == player && !sessionRecord.isExpired()) {
                return true;
            }
        }

        return false;
    }

    public void refreshActivity(String token) {
        SessionRecord sessionRecord = sessions.get(token);

        if (sessionRecord != null && !sessionRecord.isExpired()) {
            sessionRecord.refresh();
        }
    }

    private void cleanupExpiredSessions() {
        Iterator<Map.Entry<String, SessionRecord>> iterator = sessions.entrySet().iterator();

        while (iterator.hasNext()) {
            Map.Entry<String, SessionRecord> entry = iterator.next();

            if (entry.getValue().isExpired()) {
                iterator.remove();
            }
        }
    }

    private String randomToken() {
        StringBuilder token = new StringBuilder(TOKEN_LENGTH);

        for (int i = 0; i < TOKEN_LENGTH; i++) {
            token.append(TOKEN_CHARS.charAt(random.nextInt(TOKEN_CHARS.length())));
        }

        return token.toString();
    }

    private static class SessionRecord {

        private final Player player;
        private long lastActivityTime;

        private SessionRecord(Player player) {
            this.player = player;
            refresh();
        }

        private void refresh() {
            lastActivityTime = System.currentTimeMillis();
        }

        private boolean isExpired() {
            return System.currentTimeMillis() - lastActivityTime > SESSION_TIMEOUT_MS;
        }
    }
}