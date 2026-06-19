package com.questshaper.game.util;

// Thrown when the provided map data is invalid, malformed or cannot be found

    public class MapFormatException extends RuntimeException {
        public MapFormatException(String message) {
            super(message);
        }
        public MapFormatException(String message, Throwable cause) {
            super(message, cause);
        }
    }
