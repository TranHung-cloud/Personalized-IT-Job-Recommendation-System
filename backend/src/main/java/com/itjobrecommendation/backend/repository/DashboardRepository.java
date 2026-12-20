package com.itjobrecommendation.backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Job;

public interface DashboardRepository extends JpaRepository<Job, UUID> {
    @Query("SELECT COUNT(j) FROM Job j")
    long countJobs();

    @Query("SELECT COUNT(s) FROM Source s")
    long countSources();

    @Query("SELECT COUNT(a) FROM Account a WHERE a.deletedAt IS NULL")
    long countActiveAccounts();

    @Query("SELECT COUNT(ui) FROM UserInteraction ui")
    long countInteractions();

    @Query(value = """
            SELECT to_char(date_trunc(:interval, job_posted_at AT TIME ZONE :zone),
                           CASE WHEN :interval = 'month' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END) AS "bucketKey",
                   COUNT(*) AS count
            FROM job
            WHERE job_posted_at >= :startTime
            GROUP BY 1
            """, nativeQuery = true)
    List<TimeBucketCount> countJobsByPeriod(
            @Param("interval") String interval,
            @Param("zone") String zone,
            @Param("startTime") OffsetDateTime startTime);

    @Query(value = """
            SELECT to_char(date_trunc(:interval, src_crawled_at AT TIME ZONE :zone),
                           CASE WHEN :interval = 'month' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END) AS "bucketKey",
                   COUNT(*) AS total,
                   COUNT(*) FILTER (WHERE src_status = 'crawled') AS crawled,
                   COUNT(*) FILTER (WHERE src_status = 'error') AS error,
                   COUNT(*) FILTER (WHERE src_status = 'pending') AS pending,
                   COUNT(*) FILTER (WHERE src_status = 'duplicate') AS duplicate
            FROM source
            WHERE src_crawled_at >= :startTime
            GROUP BY 1
            """, nativeQuery = true)
    List<CrawlerBucketCount> countSourcesByPeriod(
            @Param("interval") String interval,
            @Param("zone") String zone,
            @Param("startTime") OffsetDateTime startTime);

    @Query(value = """
            SELECT to_char(date_trunc(:interval, acc_created_at AT TIME ZONE :zone),
                           CASE WHEN :interval = 'month' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END) AS "bucketKey",
                   COUNT(*) AS count
            FROM account
            WHERE acc_created_at >= :startTime
            GROUP BY 1
            """, nativeQuery = true)
    List<TimeBucketCount> countAccountsByPeriod(
            @Param("interval") String interval,
            @Param("zone") String zone,
            @Param("startTime") OffsetDateTime startTime);

    @Query(value = """
            SELECT to_char(date_trunc(:interval, created_at AT TIME ZONE :zone),
                           CASE WHEN :interval = 'month' THEN 'YYYY-MM' ELSE 'YYYY-MM-DD' END) AS "bucketKey",
                   COUNT(*) AS total,
                   COUNT(*) FILTER (WHERE action = 'interest') AS interest,
                   COUNT(*) FILTER (WHERE action = 'ignore') AS ignore
            FROM user_interaction
            WHERE created_at >= :startTime
            GROUP BY 1
            """, nativeQuery = true)
    List<EngagementBucketCount> countInteractionsByPeriod(
            @Param("interval") String interval,
            @Param("zone") String zone,
            @Param("startTime") OffsetDateTime startTime);

    interface TimeBucketCount {
        String getBucketKey();

        long getCount();
    }

    interface CrawlerBucketCount {
        String getBucketKey();

        long getTotal();

        long getCrawled();

        long getError();

        long getPending();

        long getDuplicate();
    }

    interface EngagementBucketCount {
        String getBucketKey();

        long getTotal();

        long getInterest();

        long getIgnore();
    }
}
