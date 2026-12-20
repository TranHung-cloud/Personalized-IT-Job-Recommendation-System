package com.itjobrecommendation.backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Job;

public interface MarketAnalyticsRepository extends JpaRepository<Job, UUID> {
    @Query(value = """
            SELECT p.pos_id AS "positionId", p.pos_name AS position, COUNT(DISTINCT j.job_id) AS "jobCount"
            FROM job j JOIN position p ON p.pos_id = j.pos_id
            WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
              AND (:allLocations OR EXISTS (
                  SELECT 1 FROM job_location jl WHERE jl.job_id = j.job_id AND jl.loc_id IN (:locationIds)
              ))
            GROUP BY p.pos_id, p.pos_name
            ORDER BY "jobCount" DESC, p.pos_name
            LIMIT :topN
            """, nativeQuery = true)
    List<PositionCount> findTopPositions(
            @Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end,
            @Param("allLocations") boolean allLocations, @Param("locationIds") List<UUID> locationIds,
            @Param("topN") int topN);

    @Query(value = """
            WITH salary_values AS (
                SELECT j.pos_id,
                       CASE WHEN j.job_exp_min <= 0 THEN 'Fresher'
                            WHEN j.job_exp_min <= 24 THEN 'Junior'
                            WHEN j.job_exp_min <= 48 THEN 'Middle'
                            ELSE 'Senior' END AS experience_level,
                       COALESCE(
                           (CAST(j.job_sal_min AS double precision) + CAST(j.job_sal_max AS double precision)) / 2,
                           CAST(j.job_sal_min AS double precision),
                           CAST(j.job_sal_max AS double precision)
                       ) AS salary
                FROM job j
                WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
                  AND j.pos_id IN (:positionIds)
                  AND j.job_exp_min IS NOT NULL
                  AND (j.job_sal_min IS NOT NULL OR j.job_sal_max IS NOT NULL)
                  AND (:allLocations OR EXISTS (
                      SELECT 1 FROM job_location jl WHERE jl.job_id = j.job_id AND jl.loc_id IN (:locationIds)
                  ))
            )
            SELECT pos_id AS "positionId",
                   percentile_cont(0.5) WITHIN GROUP (ORDER BY salary)
                       FILTER (WHERE experience_level = 'Fresher') AS fresher,
                   percentile_cont(0.5) WITHIN GROUP (ORDER BY salary)
                       FILTER (WHERE experience_level = 'Junior') AS junior,
                   percentile_cont(0.5) WITHIN GROUP (ORDER BY salary)
                       FILTER (WHERE experience_level = 'Middle') AS middle,
                   percentile_cont(0.5) WITHIN GROUP (ORDER BY salary)
                       FILTER (WHERE experience_level = 'Senior') AS senior
            FROM salary_values
            GROUP BY pos_id
            """, nativeQuery = true)
    List<SalaryMedian> findSalaryMedians(
            @Param("positionIds") List<UUID> positionIds,
            @Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end,
            @Param("allLocations") boolean allLocations, @Param("locationIds") List<UUID> locationIds);

    @Query(value = """
            SELECT j.pos_id AS "positionId", s.sk_name AS skill, COUNT(DISTINCT j.job_id) AS "jobCount"
            FROM job j JOIN job_skill js ON js.job_id = j.job_id JOIN skill s ON s.sk_id = js.sk_id
            WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
              AND j.pos_id IN (:positionIds)
              AND (:allLocations OR EXISTS (
                  SELECT 1 FROM job_location jl WHERE jl.job_id = j.job_id AND jl.loc_id IN (:locationIds)
              ))
            GROUP BY j.pos_id, s.sk_name
            """, nativeQuery = true)
    List<SkillCount> countSkillsByPosition(
            @Param("positionIds") List<UUID> positionIds,
            @Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end,
            @Param("allLocations") boolean allLocations, @Param("locationIds") List<UUID> locationIds);

    @Query(value = """
            SELECT l.loc_name AS location, COUNT(DISTINCT j.job_id) AS "jobCount"
            FROM job j JOIN job_location jl ON jl.job_id = j.job_id JOIN location l ON l.loc_id = jl.loc_id
            WHERE j.job_posted_at >= :start AND j.job_posted_at <= :end
              AND (:allLocations OR l.loc_id IN (:locationIds))
            GROUP BY l.loc_id, l.loc_name
            ORDER BY "jobCount" DESC, l.loc_name
            LIMIT :topN
            """, nativeQuery = true)
    List<LocationCount> findTopLocations(
            @Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end,
            @Param("allLocations") boolean allLocations, @Param("locationIds") List<UUID> locationIds,
            @Param("topN") int topN);

    interface PositionCount {
        UUID getPositionId();
        String getPosition();
        long getJobCount();
    }

    interface SalaryMedian {
        UUID getPositionId();
        Double getFresher();
        Double getJunior();
        Double getMiddle();
        Double getSenior();
    }

    interface SkillCount {
        UUID getPositionId();
        String getSkill();
        long getJobCount();
    }

    interface LocationCount {
        String getLocation();
        long getJobCount();
    }
}
