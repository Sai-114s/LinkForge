package com.linkforge.util;

import com.linkforge.exception.InvalidUrlException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlValidatorTest {

    private final UrlValidator validator = new UrlValidator();

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com/products/electronics",
            "http://example.com:8080/path?a=1&b=2#section",
            "  https://sub.domain.example.org/test  "
    })
    void shouldAcceptValidHttpAndHttpsUrls(String input) {
        String result = validator.validateAndNormalize(input);
        assertThat(result).isEqualTo(input.trim());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "not-a-url",
            "http://",
            "https:///missing-host",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "ftp://files.example.com/archive.zip",
            "data:text/html,<script>alert(1)</script>",
            "https://example.com/invalid space",
            "https://example.com:0/path",
            "https://user:pass@example.com/phish"
    })
    void shouldRejectInvalidOrUnsupportedUrls(String input) {
        assertThatThrownBy(() -> validator.validateAndNormalize(input))
                .isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void shouldRejectNullUrl() {
        assertThatThrownBy(() -> validator.validateAndNormalize(null))
                .isInstanceOf(InvalidUrlException.class);
    }

    @Test
    void shouldRejectUrlExceedingMaxLength() {
        String longUrl = "https://example.com/" + "a".repeat(UrlValidator.MAX_URL_LENGTH);
        assertThatThrownBy(() -> validator.validateAndNormalize(longUrl))
                .isInstanceOf(InvalidUrlException.class)
                .hasMessageContaining("2048");
    }
}
