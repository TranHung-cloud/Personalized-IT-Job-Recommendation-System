package com.itjobrecommendation.backend.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Job;
import com.itjobrecommendation.backend.entity.JobLocation;
import com.itjobrecommendation.backend.entity.id.JobLocationId;

public interface JobLocationRepository extends JpaRepository<JobLocation, JobLocationId> {
    @EntityGraph(attributePaths = "location")
    List<JobLocation> findByJob_IdIn(Collection<UUID> jobIds);

    @EntityGraph(attributePaths = "location")
    List<JobLocation> getByJob(Job job);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO job_location (job_id, loc_id)
            SELECT j.job_id, :locationId
            FROM job j JOIN source_location_raw slr ON slr.src_id = j.src_id
            WHERE slr.loc_raw_name = :rawName
            ON CONFLICT (job_id, loc_id) DO NOTHING
            """, nativeQuery = true)
    int insertByRawName(@Param("rawName") String rawName, @Param("locationId") UUID locationId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            DELETE FROM job_location jl USING job j
            WHERE jl.job_id = j.job_id AND jl.loc_id = :previousLocationId
              AND EXISTS (
                  SELECT 1 FROM source_location_raw affected
                  WHERE affected.src_id = j.src_id AND affected.loc_raw_name = :rawName
              )
              AND NOT EXISTS (
                  SELECT 1 FROM source_location_raw slr
                  JOIN location_raw lr ON lr.loc_raw_name = slr.loc_raw_name
                  WHERE slr.src_id = j.src_id AND lr.loc_id = :previousLocationId
              )
            """, nativeQuery = true)
    int deletePreviousByRawName(@Param("rawName") String rawName, @Param("previousLocationId") UUID previousLocationId);

    @Query("""
            SELECT r.location.id, COUNT(DISTINCT r.job.id) FROM JobLocation r
            WHERE r.location.id IN :ids GROUP BY r.location.id
            """)
    List<Object[]> countJobsByLocationIds(@Param("ids") List<UUID> ids);

    @Modifying
    @Query("DELETE FROM JobLocation r WHERE r.location.id = :id")
    void deleteByLocationId(@Param("id") UUID id);
}
