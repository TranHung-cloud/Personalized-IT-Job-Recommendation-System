package com.itjobrecommendation.backend.repository;

import com.itjobrecommendation.backend.dto.AdminCompanyDTO.JobView;
import com.itjobrecommendation.backend.dto.AdminCompanyDTO.Summary;
import com.itjobrecommendation.backend.entity.Company;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminCompanyRepository extends JpaRepository<Company, UUID> {
        @Query(value = """
                        SELECT c.co_id AS id, c.co_name AS name, NULLIF(c.co_logo_path, '') IS NOT NULL AS "hasLogo",
                               COALESCE(j.job_count, 0) AS "jobCount", COALESCE(u.user_count, 0) AS "userCount"
                        FROM company c
                        LEFT JOIN (SELECT co_id, COUNT(*) AS job_count FROM job GROUP BY co_id) j ON j.co_id = c.co_id
                        LEFT JOIN (
                            SELECT w.co_id, COUNT(DISTINCT p.acc_id) AS user_count
                            FROM work_experience w JOIN profile p ON p.pf_id = w.pf_id
                            JOIN account a ON a.acc_id = p.acc_id WHERE a.acc_deleted_at IS NULL GROUP BY w.co_id
                        ) u ON u.co_id = c.co_id
                        ORDER BY LOWER(c.co_name), c.co_id
                        """, nativeQuery = true)
        List<Summary> summaries();

        @Query(value = """
                        SELECT j.job_id AS id, j.job_title AS title, s.site_name AS "siteName", src.src_url AS "sourceUrl"
                        FROM job j LEFT JOIN source src ON src.src_id = j.src_id LEFT JOIN site s ON s.site_id = src.site_id
                        WHERE j.co_id = :id AND j.job_title ILIKE :pattern ESCAPE '!'
                        ORDER BY j.job_posted_at DESC NULLS LAST, j.job_id LIMIT :limit OFFSET :offset
                        """, nativeQuery = true)
        List<JobView> jobs(@Param("id") UUID id, @Param("pattern") String pattern,
                        @Param("limit") int limit, @Param("offset") long offset);

        @Query(value = """
                        SELECT COUNT(*) FROM job WHERE co_id = :id AND job_title ILIKE :pattern ESCAPE '!'
                        """, nativeQuery = true)
        long jobCount(@Param("id") UUID id, @Param("pattern") String pattern);

        @Query(value = """
                        SELECT COUNT(DISTINCT a.acc_id) FROM work_experience w
                        JOIN profile p ON p.pf_id = w.pf_id JOIN account a ON a.acc_id = p.acc_id
                        WHERE w.co_id = :id AND a.acc_deleted_at IS NULL AND a.acc_email ILIKE :pattern ESCAPE '!'
                        """, nativeQuery = true)
        long memberCount(@Param("id") UUID id, @Param("pattern") String pattern);

        @Query(value = """
                        WITH members AS (
                            SELECT DISTINCT a.acc_id, a.acc_email FROM work_experience w
                            JOIN profile p ON p.pf_id = w.pf_id JOIN account a ON a.acc_id = p.acc_id
                            WHERE w.co_id = :id AND a.acc_deleted_at IS NULL AND a.acc_email ILIKE :pattern ESCAPE '!'
                            ORDER BY a.acc_email, a.acc_id LIMIT :limit OFFSET :offset
                        )
                        SELECT m.acc_id AS id, m.acc_email AS email, pos.pos_name AS position,
                               w.month_start AS "startAt", w.month_end AS "endAt"
                        FROM members m JOIN profile p ON p.acc_id = m.acc_id
                        JOIN work_experience w ON w.pf_id = p.pf_id AND w.co_id = :id
                        JOIN position pos ON pos.pos_id = w.pos_id
                        ORDER BY m.acc_email, m.acc_id, w.month_start DESC, w.pos_id
                        """, nativeQuery = true)
        List<MemberExperienceRow> memberRows(@Param("id") UUID id, @Param("pattern") String pattern,
                        @Param("limit") int limit, @Param("offset") long offset);

        @Query(value = """
                        SELECT co_id FROM company WHERE co_id IN (:ids) ORDER BY co_id FOR UPDATE
                        """, nativeQuery = true)
        List<UUID> lock(@Param("ids") List<UUID> ids);

        @Query("SELECT c.logoPath FROM Company c WHERE c.id = :id")
        String logoPath(@Param("id") UUID id);

        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query("""
                        UPDATE Company c SET c.name = :name, c.normalizedName = :normalizedName,
                                             c.logoPath = :logoPath WHERE c.id = :id
                        """)
        int update(@Param("id") UUID id, @Param("name") String name,
                        @Param("normalizedName") String normalizedName, @Param("logoPath") String logoPath);

        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query(value = """
                        INSERT INTO work_experience (pf_id, co_id, pos_id, month_start, month_end)
                        SELECT pf_id, :targetId, pos_id, month_start, month_end FROM work_experience WHERE co_id = :sourceId
                        ON CONFLICT (pf_id, co_id, pos_id, month_start) DO UPDATE SET month_end = CASE
                            WHEN work_experience.month_end IS NULL OR EXCLUDED.month_end IS NULL THEN NULL
                            ELSE GREATEST(work_experience.month_end, EXCLUDED.month_end) END
                        """, nativeQuery = true)
        int copyExperiences(@Param("sourceId") UUID sourceId, @Param("targetId") UUID targetId);

        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query(value = "DELETE FROM work_experience WHERE co_id = :sourceId", nativeQuery = true)
        int deleteSourceExperiences(@Param("sourceId") UUID sourceId);

        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query(value = "UPDATE job SET co_id = :targetId WHERE co_id = :sourceId", nativeQuery = true)
        int moveJobs(@Param("sourceId") UUID sourceId, @Param("targetId") UUID targetId);

        @Modifying(flushAutomatically = true, clearAutomatically = true)
        @Query("DELETE FROM Company c WHERE c.id = :sourceId")
        int deleteCompany(@Param("sourceId") UUID sourceId);

        interface MemberExperienceRow {
                UUID getId();

                String getEmail();

                String getPosition();

                LocalDate getStartAt();

                LocalDate getEndAt();
        }
}
