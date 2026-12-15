package com.urlshortener.repository;

import com.urlshortener.model.ShortUrl;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link ShortUrl} persistence,
 * supporting atomic click count updates, soft deactivation, and expiration queries.
 */
@Repository
public interface ShortUrlRepository extends JpaRepository<ShortUrl, Long> {

    Optional<ShortUrl> findByShortCode(String shortCode);

    Optional<ShortUrl> findByShortCodeAndIsActiveTrue(String shortCode);

    boolean existsByShortCode(String shortCode);

    @org.springframework.transaction.annotation.Transactional
    @Modifying
    @Query("UPDATE ShortUrl s SET s.clickCount = s.clickCount + :delta WHERE s.shortCode = :shortCode")
    void incrementClickCount(@Param("shortCode") String shortCode, @Param("delta") long delta);

    @org.springframework.transaction.annotation.Transactional
    @Modifying
    @Query("UPDATE ShortUrl s SET s.isActive = false WHERE s.shortCode = :shortCode")
    void deactivate(@Param("shortCode") String shortCode);

    List<ShortUrl> findTop20ByOrderByCreatedAtDesc();

    long countByExpiresAtBeforeAndIsActiveTrue(Instant now);
}
