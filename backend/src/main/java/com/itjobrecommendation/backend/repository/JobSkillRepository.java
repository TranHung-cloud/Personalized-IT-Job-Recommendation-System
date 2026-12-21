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
import com.itjobrecommendation.backend.entity.JobSkill;
import com.itjobrecommendation.backend.entity.id.JobSkillId;

public interface JobSkillRepository extends JpaRepository<JobSkill, JobSkillId> {
    @EntityGraph(attributePaths = "skill")
    List<JobSkill> findByJob_IdIn(Collection<UUID> jobIds);

    @EntityGraph(attributePaths = "skill")
    List<JobSkill> getByJob(Job job);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            INSERT INTO job_skill (job_id, sk_id)
            SELECT j.job_id, :skillId
            FROM job j JOIN source_skill_raw ssr ON ssr.src_id = j.src_id
            WHERE ssr.sk_raw_name = :rawName
            ON CONFLICT (job_id, sk_id) DO NOTHING
            """, nativeQuery = true)
    int insertByRawName(@Param("rawName") String rawName, @Param("skillId") UUID skillId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = """
            DELETE FROM job_skill js USING job j
            WHERE js.job_id = j.job_id AND js.sk_id = :previousSkillId
              AND EXISTS (
                  SELECT 1 FROM source_skill_raw affected
                  WHERE affected.src_id = j.src_id AND affected.sk_raw_name = :rawName
              )
              AND NOT EXISTS (
                  SELECT 1 FROM source_skill_raw ssr
                  JOIN skill_raw sr ON sr.sk_raw_name = ssr.sk_raw_name
                  WHERE ssr.src_id = j.src_id AND sr.sk_id = :previousSkillId
              )
            """, nativeQuery = true)
    int deletePreviousByRawName(@Param("rawName") String rawName, @Param("previousSkillId") UUID previousSkillId);

    @Query("""
            SELECT r.skill.id, COUNT(DISTINCT r.job.id) FROM JobSkill r
            WHERE r.skill.id IN :ids GROUP BY r.skill.id
            """)
    List<Object[]> countJobsBySkillIds(@Param("ids") List<UUID> ids);

    @Modifying
    @Query("DELETE FROM JobSkill r WHERE r.skill.id = :id")
    void deleteBySkillId(@Param("id") UUID id);
}
