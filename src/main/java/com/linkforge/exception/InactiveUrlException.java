package com.linkforge.exception;

/**
 * Thrown when a requested short URL has been deactivated.
 */
public class InactiveUrlException extends RuntimeException {

    public InactiveUrlException(String message) {
        super(message);
    }
}
