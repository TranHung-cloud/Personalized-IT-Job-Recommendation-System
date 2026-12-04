package com.itjobrecommendation.backend.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.itjobrecommendation.backend.dto.MarketAnalyticsDTO;
import com.itjobrecommendation.backend.service.MarketAnalyticsService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/admin/market-analytics")
@RequiredArgsConstructor
public class MarketAnalyticsController {

    private final MarketAnalyticsService marketAnalyticsService;

    @GetMapping
    public ResponseEntity<MarketAnalyticsDTO> getAnalytics(
            @RequestParam(defaultValue = "1y") String range,
            @RequestParam(defaultValue = "10") int topN,
            @RequestParam(required = false) List<UUID> locationIds) {
        return ResponseEntity.ok(marketAnalyticsService.getAnalytics(range, topN, locationIds));
    }
}
