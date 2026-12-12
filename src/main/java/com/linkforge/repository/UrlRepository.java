package com.linkforge.repository;

import com.linkforge.entity.Url;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Url} entities.
 */
public interface UrlRepository extends JpaRepository<Url, Long> {

    Optional<Url> findByShortCode(String shortCode);

    boolean existsByShortCode(String shortCode);

    Page<Url> findByUserId(Long userId, Pageable pageable);

    @Query("""
            SELECT u FROM Url u
            WHERE u.user.id = :userId
              AND (LOWER(u.shortCode) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(u.originalUrl) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<Url> findByUserIdAndSearch(
            @Param("userId") Long userId,
            @Param("search") String search,
            Pageable pageable
    );

    @Transactional
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Url u SET u.clickCount = u.clickCount + 1 WHERE u.shortCode = :shortCode")
    int incrementClickCountByShortCode(@Param("shortCode") String shortCode);
}
