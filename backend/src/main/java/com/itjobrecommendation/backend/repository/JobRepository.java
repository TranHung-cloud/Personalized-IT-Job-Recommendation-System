package com.itjobrecommendation.backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Job;
import com.itjobrecommendation.backend.entity.Source;

public interface JobRepository extends JpaRepository<Job, UUID>, JpaSpecificationExecutor<Job> {
      @Override
      @EntityGraph(attributePaths = { "company", "source", "source.site", "position", "workMode", "qualification" })
      Page<Job> findAll(Specification<Job> specification, Pageable pageable);

      @EntityGraph(attributePaths = { "company", "source", "workMode" })
      @Query("""
                  select j
                  from Job j
                  left join j.company c
                  where j.expiredAt > :now
                    and exists (
                          select ui.id.jobId
                          from UserInteraction ui
                          where ui.job = j
                            and ui.id.accountId = :accountId
                            and ui.action = com.itjobrecommendation.backend.entity.enums.UserInteractionAction.interest
                    )
                    and (:search = ''
                          or lower(j.title) like concat('%', :search, '%')
                          or lower(c.name) like concat('%', :search, '%'))
                  """)
      Page<Job> findInterestedJobs(
                  @Param("accountId") UUID accountId,
                  @Param("now") OffsetDateTime now,
                  @Param("search") String search,
                  Pageable pageable);

      @Modifying(flushAutomatically = true, clearAutomatically = true)
      @Query(value = """
                  UPDATE job SET pos_id = :positionId
                  WHERE src_id IN (SELECT src_id FROM source WHERE pos_raw_name = :rawName)
                  """, nativeQuery = true)
      int updatePositionByRawName(@Param("rawName") String rawName, @Param("positionId") UUID positionId);

      @Modifying(flushAutomatically = true, clearAutomatically = true)
      @Query(value = """
                  UPDATE job SET wm_id = :workModeId
                  WHERE src_id IN (SELECT src_id FROM source WHERE wm_raw_name = :rawName)
                  """, nativeQuery = true)
      int updateWorkModeByRawName(@Param("rawName") String rawName, @Param("workModeId") UUID workModeId);

      String MATCH_ELIGIBILITY_QUERY = """
                  select j
                  from Job j
                  join j.source s
                  where j.expiredAt >= :expirationBoundary
                    and (s.positionRaw is null or s.positionRaw.status not in (
                          com.itjobrecommendation.backend.entity.enums.RawValueStatus.pending,
                          com.itjobrecommendation.backend.entity.enums.RawValueStatus.review
                    ))
                    and (s.workModeRaw is null or s.workModeRaw.status not in (
                          com.itjobrecommendation.backend.entity.enums.RawValueStatus.pending,
                          com.itjobrecommendation.backend.entity.enums.RawValueStatus.review
                    ))
                    and not exists (
                          select ssr
                          from SourceSkillRaw ssr
                          where ssr.source = s
                            and ssr.skillRaw.status in (
                                  com.itjobrecommendation.backend.entity.enums.RawValueStatus.pending,
                                  com.itjobrecommendation.backend.entity.enums.RawValueStatus.review
                            )
                    )
                    and not exists (
                          select slr
                          from SourceLocationRaw slr
                          where slr.source = s
                            and slr.locationRaw.status in (
                                  com.itjobrecommendation.backend.entity.enums.RawValueStatus.pending,
                                  com.itjobrecommendation.backend.entity.enums.RawValueStatus.review
                            )
                    )
                  """;
      String MATCH_ACCOUNT_FILTER = """
                    and j.id not in :excludedJobIds
                    and not exists (
                          select ui.id.jobId
                          from UserInteraction ui
                          where ui.id.accountId = :accountId and ui.id.jobId = j.id
                    )
                  """;

      @EntityGraph(attributePaths = { "company", "position", "workMode", "qualification" })
      @Query(MATCH_ELIGIBILITY_QUERY + MATCH_ACCOUNT_FILTER)
      List<Job> findMatchCandidates(
                  @Param("expirationBoundary") OffsetDateTime expirationBoundary,
                  @Param("accountId") UUID accountId,
                  @Param("excludedJobIds") List<UUID> excludedJobIds);

      @EntityGraph(attributePaths = { "company", "position", "workMode", "qualification" })
      @Query(MATCH_ELIGIBILITY_QUERY)
      List<Job> findRankingCandidates(@Param("expirationBoundary") OffsetDateTime expirationBoundary);

      @EntityGraph(attributePaths = { "company", "position", "workMode", "qualification" })
      @Query(MATCH_ELIGIBILITY_QUERY + MATCH_ACCOUNT_FILTER + " and j.id in :candidateJobIds")
      List<Job> findCachedMatchCandidates(
                  @Param("expirationBoundary") OffsetDateTime expirationBoundary,
                  @Param("accountId") UUID accountId,
                  @Param("excludedJobIds") List<UUID> excludedJobIds,
                  @Param("candidateJobIds") List<UUID> candidateJobIds);

      List<Job> findBySourceIn(List<Source> sources);

      @Query("""
                  SELECT j.position.id, COUNT(j.id) FROM Job j
                  WHERE j.position.id IN :ids GROUP BY j.position.id
                  """)
      List<Object[]> countJobsByPositionIds(@Param("ids") List<UUID> ids);

      @Modifying
      @Query("UPDATE Job j SET j.position = null WHERE j.position.id = :id")
      void clearPositionById(@Param("id") UUID id);

      @Query("""
                  SELECT j.workMode.id, COUNT(j.id) FROM Job j
                  WHERE j.workMode.id IN :ids GROUP BY j.workMode.id
                  """)
      List<Object[]> countJobsByWorkModeIds(@Param("ids") List<UUID> ids);

      @Modifying
      @Query("UPDATE Job j SET j.workMode = null WHERE j.workMode.id = :id")
      void clearWorkModeById(@Param("id") UUID id);
}
