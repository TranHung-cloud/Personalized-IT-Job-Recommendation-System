package com.itjobrecommendation.backend.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.itjobrecommendation.backend.entity.Company;

public interface CompanyRepository extends JpaRepository<Company, UUID> {
    java.util.List<Company> findTop20ByNameContainingIgnoreCaseOrderByNameAsc(String name);
    java.util.Optional<Company> findFirstByNormalizedName(String normalizedName);
    java.util.Optional<Company> findByTaxCode(String taxCode);
    java.util.Optional<Company> findBySelectionKey(String selectionKey);

    @Modifying
    @Query(value = """
            INSERT INTO company (co_id, co_name, co_name_norm, co_tax_code, co_domain, co_selection_key)
            VALUES (:id, :name, :normalizedName, :taxCode, :domain, :selectionKey)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insertVerified(@Param("id") UUID id, @Param("name") String name,
            @Param("normalizedName") String normalizedName, @Param("taxCode") String taxCode,
            @Param("domain") String domain, @Param("selectionKey") String selectionKey);
}
