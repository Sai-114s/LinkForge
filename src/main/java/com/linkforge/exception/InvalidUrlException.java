package com.linkforge.exception;

/**
 * Thrown when a submitted URL fails syntax, scheme, or length validation.
 */
public class InvalidUrlException extends RuntimeException {

    public InvalidUrlException(String message) {
        super(message);
    }
}
