package com.linkforge.util;

import com.linkforge.exception.InvalidUrlException;
import org.springframework.stereotype.Component;

import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates and normalizes target URLs before short-link creation.
 */
@Component
public class UrlValidator {

    public static final int MAX_URL_LENGTH = 2048;
    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    /**
     * Validates that the supplied URL is non-empty, within the maximum allowed length,
     * syntactically well-formed, and uses an HTTP or HTTPS scheme with a valid host.
     *
     * @param rawUrl raw URL string provided by the caller
     * @return trimmed valid URL string
     */
    public String validateAndNormalize(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new InvalidUrlException("Original URL must not be empty");
        }

        String trimmed = rawUrl.trim();
        if (trimmed.length() > MAX_URL_LENGTH) {
            throw new InvalidUrlException(
                    "Original URL must not exceed " + MAX_URL_LENGTH + " characters"
            );
        }

        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException ex) {
            throw new InvalidUrlException("Malformed URL: " + ex.getReason());
        }

        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase(Locale.ROOT))) {
            throw new InvalidUrlException("Only HTTP and HTTPS URLs are allowed");
        }

        if (uri.isOpaque() || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new InvalidUrlException("URL must contain a valid host");
        }

        if (uri.getRawUserInfo() != null) {
            throw new InvalidUrlException("URL must not contain embedded credentials");
        }

        int port = uri.getPort();
        if (port != -1 && (port < 1 || port > 65535)) {
            throw new InvalidUrlException("URL contains an invalid port");
        }

        try {
            uri.toURL();
        } catch (MalformedURLException | IllegalArgumentException ex) {
            throw new InvalidUrlException("Malformed URL: " + ex.getMessage());
        }

        return trimmed;
    }
}
