package com.linkforge.repository;

import com.linkforge.entity.ClickEvent;
import com.linkforge.entity.Url;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
class UrlRepositoryTest {

    @Autowired
    private UrlRepository urlRepository;

    @Autowired
    private ClickEventRepository clickEventRepository;

    @Test
    void shouldPersistUrlAndClickEventRelationship() {
        Url url = new Url("https://example.com/docs", "abc1234", LocalDateTime.now().plusDays(30));
        Url savedUrl = urlRepository.saveAndFlush(url);

        assertThat(savedUrl.getId()).isNotNull();
        assertThat(savedUrl.getCreatedAt()).isNotNull();
        assertThat(savedUrl.getClickCount()).isZero();
        assertThat(savedUrl.getActive()).isTrue();

        ClickEvent clickEvent = new ClickEvent(savedUrl, savedUrl.getShortCode());
        ClickEvent savedClick = clickEventRepository.saveAndFlush(clickEvent);

        assertThat(savedClick.getId()).isNotNull();
        assertThat(savedClick.getClickedAt()).isNotNull();
        assertThat(savedClick.getShortCode()).isEqualTo("abc1234");
        assertThat(clickEventRepository.countByShortCode("abc1234")).isEqualTo(1L);
    }

    @Test
    void shouldEnforceUniqueConstraintOnShortCode() {
        urlRepository.saveAndFlush(new Url("https://example.com/one", "dup0001", null));

        Url duplicate = new Url("https://example.com/two", "dup0001", null);
        assertThatThrownBy(() -> urlRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldIncrementClickCountAtomically() {
        urlRepository.saveAndFlush(new Url("https://example.com/clicks", "clk001", null));

        int updated = urlRepository.incrementClickCountByShortCode("clk001");

        assertThat(updated).isEqualTo(1);
        Url reloaded = urlRepository.findByShortCode("clk001").orElseThrow();
        assertThat(reloaded.getClickCount()).isEqualTo(1L);
    }
}
