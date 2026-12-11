package com.linkforge.util;

import com.linkforge.config.LinkForgeProperties;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ShortCodeGeneratorTest {

    private static final Pattern BASE62_PATTERN = Pattern.compile("^[0-9A-Za-z]+$");

    @Test
    void shouldGenerateSixCharacterBase62CodesByDefault() {
        LinkForgeProperties properties = new LinkForgeProperties(
                "http://localhost:8080",
                6,
                720,
                Duration.ofHours(24)
        );
        ShortCodeGenerator generator = new ShortCodeGenerator(properties);

        Set<String> generated = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            String code = generator.generate();
            assertThat(code).hasSize(6);
            assertThat(BASE62_PATTERN.matcher(code).matches()).isTrue();
            generated.add(code);
        }
        assertThat(generated.size()).isGreaterThan(45);
    }

    @Test
    void shouldRejectNonPositiveLength() {
        LinkForgeProperties properties = new LinkForgeProperties(
                "http://localhost:8080",
                6,
                720,
                Duration.ofHours(24)
        );
        ShortCodeGenerator generator = new ShortCodeGenerator(properties);

        assertThatThrownBy(() -> generator.generate(0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
