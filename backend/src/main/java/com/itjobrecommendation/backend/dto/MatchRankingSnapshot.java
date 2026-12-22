package com.itjobrecommendation.backend.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Bounded ranking data only; job metadata and eligibility are read fresh. */
public record MatchRankingSnapshot(Criteria criteria, List<Candidate> candidates, boolean complete) {
    public record Education(String name, Integer level) {}

    public record Criteria(List<UUID> skills, List<Education> education, Map<UUID, Long> experienceMonths,
            List<UUID> positions, List<UUID> locations, List<UUID> workModes, Integer expectedSalaryMin,
            List<Integer> scoring, LocalDate eligibleDate, String algorithm) {}

    public record Candidate(UUID jobId, double score, String location,
            List<String> matchedReasons, List<String> unmatchedReasons) {}
}
