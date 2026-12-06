package com.itjobrecommendation.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

import org.hibernate.annotations.UuidGenerator;

@Entity
@Table(name = "company")
@Getter
@Setter
@NoArgsConstructor
public class Company {
    @Id
    @GeneratedValue
    @UuidGenerator
    @Column(name = "co_id", columnDefinition = "uuid")
    private UUID id;
    @Column(name = "co_name")
    private String name;
    @Column(name = "co_name_norm")
    private String normalizedName;
    @Column(name = "co_logo_path")
    private String logoPath;
    @Column(name = "co_tax_code", length = 13, unique = true)
    private String taxCode;
    @Column(name = "co_domain", length = 253)
    private String domain;
    @Column(name = "co_selection_key", length = 64, unique = true)
    private String selectionKey;
}
