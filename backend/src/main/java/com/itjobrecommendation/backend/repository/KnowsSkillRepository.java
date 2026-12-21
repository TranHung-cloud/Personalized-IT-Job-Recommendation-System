package com.itjobrecommendation.backend.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.KnowsSkill;
import com.itjobrecommendation.backend.entity.Profile;
import com.itjobrecommendation.backend.entity.id.KnowsSkillId;

public interface KnowsSkillRepository extends JpaRepository<KnowsSkill, KnowsSkillId> {
    void deleteByProfile(Profile profile);

    @EntityGraph(attributePaths = "skill")
    List<KnowsSkill> findByProfile(Profile profile);

    @Modifying
    @Query("DELETE FROM KnowsSkill r WHERE r.skill.id = :id")
    void deleteBySkillId(@Param("id") UUID id);
}
