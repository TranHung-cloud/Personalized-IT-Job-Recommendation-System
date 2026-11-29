package com.itjobrecommendation.backend.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
public class JobViewDTO {
    private UUID jobId;
    private String title;
    private String companyName;
    private UUID companyId;
    private String salary;
    private String experience;
    private List<String> location;
    private List<String> skills;
}
