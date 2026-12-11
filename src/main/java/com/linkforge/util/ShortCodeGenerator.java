package com.linkforge.util;

import com.linkforge.config.LinkForgeProperties;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Cryptographically strong Base62 short-code generator backed by {@link SecureRandom}.
 */
@Component
public class ShortCodeGenerator {

    private final SecureRandom secureRandom;
    private final int defaultLength;

    public ShortCodeGenerator(LinkForgeProperties properties) {
        this.secureRandom = new SecureRandom();
        this.defaultLength = properties.shortCodeLength();
    }

    /**
     * Generates a random Base62 short code using the configured default length.
     *
     * @return random Base62 short code
     */
    public String generate() {
        return generate(defaultLength);
    }

    /**
     * Generates a random Base62 short code of the given length.
     *
     * @param length number of characters to generate (must be positive)
     * @return random Base62 short code
     */
    public String generate(int length) {
        if (length <= 0) {
            throw new IllegalArgumentException("Short code length must be positive");
        }

        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            int index = secureRandom.nextInt(Base62Encoder.ALPHABET.length());
            code.append(Base62Encoder.ALPHABET.charAt(index));
        }
        return code.toString();
    }
}
