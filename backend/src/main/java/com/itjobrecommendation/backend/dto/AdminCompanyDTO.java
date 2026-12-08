package com.itjobrecommendation.backend.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class AdminCompanyDTO {
    private AdminCompanyDTO() {
    }

    public record Summary(UUID id, String name, boolean hasLogo, long jobCount, long userCount) {
    }

    public record SimilarCompany(UUID id, String name, boolean hasLogo, long jobCount, long userCount,
            double similarity) {
    }

    public record CompanyView(UUID id, String name, boolean hasLogo, long jobCount, long userCount,
            int similarCompanyCount, List<SimilarCompany> similarCompanies) {
    }

    public record JobView(UUID id, String title, String siteName, String sourceUrl) {
    }

    public record Experience(String position, LocalDate startAt, LocalDate endAt) {
    }

    public record Member(UUID id, String email, List<Experience> experiences) {
    }
}
