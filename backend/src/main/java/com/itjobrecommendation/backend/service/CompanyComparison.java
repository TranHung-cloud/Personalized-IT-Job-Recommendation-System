package com.itjobrecommendation.backend.service;

import java.util.List;

/** Name similarity only suggests a comparison; it never merges records automatically. */
final class CompanyComparison {
    private CompanyComparison() {}

    static double score(String left, String right) {
        if (left.isBlank() || right.isBlank()) return 0;
        if (left.equals(right)) return 1;
        // Short brand names need an exact match: one character can identify another company.
        if (left.length() <= 4 || right.length() <= 4) return 0;
        return Math.max(similarity(left, right), similarity(right, left));
    }

    static double similarity(String left, String right) {
        if (left.isBlank() || right.isBlank()) return 0;
        if (left.equals(right)) return 1;
        if (right.startsWith(left)) return .85 + .15 * left.length() / right.length();
        if (left.startsWith(right)) return .75 + .25 * right.length() / left.length();
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) previous[j] = j;
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(previous[j] + 1, current[j - 1] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        double editScore = 1 - (double) previous[right.length()] / Math.max(left.length(), right.length());
        List<String> leftTokens = List.of(left.split("\\s+"));
        List<String> rightTokens = List.of(right.split("\\s+"));
        long overlap = leftTokens.stream().filter(rightTokens::contains).distinct().count();
        double tokenScore = (double) overlap / (leftTokens.size() + rightTokens.size() - overlap);
        return Math.max(editScore, tokenScore);
    }
}
