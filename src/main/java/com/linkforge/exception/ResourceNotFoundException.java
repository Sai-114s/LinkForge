package com.linkforge.exception;

/**
 * Thrown when a requested resource (such as a short URL) does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
