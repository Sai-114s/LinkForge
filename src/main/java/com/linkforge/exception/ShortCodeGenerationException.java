package com.linkforge.exception;

/**
 * Thrown when a unique short code cannot be generated within the configured retry limit.
 */
public class ShortCodeGenerationException extends RuntimeException {

    public ShortCodeGenerationException(String message) {
        super(message);
    }

    public ShortCodeGenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
