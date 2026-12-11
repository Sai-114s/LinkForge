package com.linkforge.exception;

/**
 * Thrown when attempting to create or assign a short code that already exists.
 */
public class DuplicateShortCodeException extends RuntimeException {

    public DuplicateShortCodeException(String message) {
        super(message);
    }
}
