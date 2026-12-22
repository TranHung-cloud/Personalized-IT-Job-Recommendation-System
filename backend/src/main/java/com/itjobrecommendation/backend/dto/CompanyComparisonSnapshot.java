package com.itjobrecommendation.backend.dto;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record CompanyComparisonSnapshot(List<Name> names, Map<UUID, List<Scored>> matches) {
    public record Name(UUID id, String normalized) {}
    public record Scored(UUID id, double score) {}
}
