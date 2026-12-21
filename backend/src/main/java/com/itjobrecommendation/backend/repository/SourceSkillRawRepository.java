package com.itjobrecommendation.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.SourceSkillRaw;
import com.itjobrecommendation.backend.entity.id.SourceSkillRawId;

public interface SourceSkillRawRepository extends JpaRepository<SourceSkillRaw, SourceSkillRawId> {
    List<SourceSkillRaw> findSourceBySkillRawRawName(String rawName);

    @Modifying
    @Query("DELETE FROM SourceSkillRaw r WHERE r.skillRaw.rawName IN :rawNames")
    void deleteByRawNames(@Param("rawNames") List<String> rawNames);
}
