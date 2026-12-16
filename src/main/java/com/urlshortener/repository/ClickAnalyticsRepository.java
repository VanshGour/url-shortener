package com.urlshortener.repository;

import com.urlshortener.model.ClickAnalytics;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

/**
 * Spring Data JPA repository for {@link ClickAnalytics} persistence and
 * dimensional aggregations across browsers, operating systems, devices, referers, and countries.
 */
@Repository
public interface ClickAnalyticsRepository extends JpaRepository<ClickAnalytics, Long> {

    long countByShortCode(String shortCode);

    long countByShortCodeAndClickedAtAfter(String shortCode, Instant since);

    List<ClickAnalytics> findTop50ByShortCodeOrderByClickedAtDesc(String shortCode);

    @Query("SELECT COALESCE(c.browser, 'Unknown'), COUNT(c) FROM ClickAnalytics c WHERE c.shortCode = :shortCode GROUP BY c.browser ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByBrowser(@Param("shortCode") String shortCode);

    @Query("SELECT COALESCE(c.operatingSystem, 'Unknown'), COUNT(c) FROM ClickAnalytics c WHERE c.shortCode = :shortCode GROUP BY c.operatingSystem ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByOperatingSystem(@Param("shortCode") String shortCode);

    @Query("SELECT COALESCE(c.deviceType, 'Unknown'), COUNT(c) FROM ClickAnalytics c WHERE c.shortCode = :shortCode GROUP BY c.deviceType ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByDeviceType(@Param("shortCode") String shortCode);

    @Query("SELECT COALESCE(c.referer, 'Direct / None'), COUNT(c) FROM ClickAnalytics c WHERE c.shortCode = :shortCode GROUP BY c.referer ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByReferer(@Param("shortCode") String shortCode);

    @Query("SELECT COALESCE(c.country, 'Unknown'), COUNT(c) FROM ClickAnalytics c WHERE c.shortCode = :shortCode GROUP BY c.country ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByCountry(@Param("shortCode") String shortCode);
}
