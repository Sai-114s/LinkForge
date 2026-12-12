package com.linkforge.repository;

import com.linkforge.entity.ClickEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link ClickEvent} entities.
 */
public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {

    long countByShortCode(String shortCode);

    @Query("SELECT MAX(c.clickedAt) FROM ClickEvent c WHERE c.shortCode = :shortCode")
    Optional<LocalDateTime> findLastClickedAtByShortCode(@Param("shortCode") String shortCode);

    @Query("""
            SELECT CAST(c.clickedAt AS LocalDate), COUNT(c)
            FROM ClickEvent c
            WHERE c.shortCode = :shortCode AND c.clickedAt >= :since
            GROUP BY CAST(c.clickedAt AS LocalDate)
            ORDER BY CAST(c.clickedAt AS LocalDate) ASC
            """)
    List<Object[]> findDailyClicksSince(@Param("shortCode") String shortCode, @Param("since") LocalDateTime since);

    void deleteByUrlId(Long urlId);

    List<ClickEvent> findByShortCodeAndClickedAtBetweenOrderByClickedAtDesc(
            String shortCode,
            LocalDateTime start,
            LocalDateTime end
    );
}
