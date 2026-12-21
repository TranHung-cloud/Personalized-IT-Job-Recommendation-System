package com.itjobrecommendation.backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.SourceLocationRaw;
import com.itjobrecommendation.backend.entity.id.SourceLocationRawId;

public interface SourceLocationRawRepository extends JpaRepository<SourceLocationRaw, SourceLocationRawId> {
    List<SourceLocationRaw> findSourceByLocationRawRawName(String locationRawName);

    @Modifying
    @Query("DELETE FROM SourceLocationRaw r WHERE r.locationRaw.rawName IN :rawNames")
    void deleteByRawNames(@Param("rawNames") List<String> rawNames);
}
