package com.linkforge.exception;

/**
 * Thrown when a requested short URL has passed its expiration timestamp.
 */
public class ExpiredUrlException extends RuntimeException {

    public ExpiredUrlException(String message) {
        super(message);
    }
}
