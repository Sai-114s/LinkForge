package com.linkforge.repository;

import com.linkforge.entity.ClickEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Spring Data JPA repository for {@link ClickEvent} entities.
 */
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {

    long countByShortCode(String shortCode);

    List<ClickEvent> findByShortCodeAndClickedAtBetweenOrderByClickedAtDesc(
            String shortCode,
            LocalDateTime start,
            LocalDateTime end
    );
}
