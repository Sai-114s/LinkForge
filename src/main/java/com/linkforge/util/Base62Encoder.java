package com.linkforge.util;

/**
 * Stateless Base62 encoding utility for deterministic short-code generation.
 */
public final class Base62Encoder {

    public static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int BASE = ALPHABET.length();

    private Base62Encoder() {
        // Utility class
    }

    /**
     * Encodes a non-negative integer into its Base62 string representation.
     *
     * @param value non-negative number to encode
     * @return Base62 encoded string
     */
    public static String encode(long value) {
        if (value < 0) {
            throw new IllegalArgumentException("Value to Base62-encode must be non-negative");
        }
        if (value == 0) {
            return String.valueOf(ALPHABET.charAt(0));
        }

        StringBuilder encoded = new StringBuilder();
        long remaining = value;
        while (remaining > 0) {
            int remainder = (int) (remaining % BASE);
            encoded.append(ALPHABET.charAt(remainder));
            remaining /= BASE;
        }
        return encoded.reverse().toString();
    }
}
