package com.itjobrecommendation.backend.controller;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.itjobrecommendation.backend.dto.CompanySuggestionDTO;
import com.itjobrecommendation.backend.service.CompanyService;
import com.itjobrecommendation.backend.service.AccountService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/companies")
@RequiredArgsConstructor
public class CompanyController {
    private final CompanyService companyService;
    private final AccountService accountService;

    @GetMapping("/search")
    public ResponseEntity<List<CompanySuggestionDTO>> searchCompanies(
            @RequestParam(defaultValue = "") String keyword,
            HttpServletRequest request) {
        var accountId = accountService.getCurrentAccount().getId();
        return ResponseEntity.ok(companyService.searchCompanies(keyword, accountId + ":" + request.getRemoteAddr(), accountId));
    }

    @PostMapping("/tax-lookup")
    public CompanySuggestionDTO lookupTaxCode(@Valid @RequestBody TaxLookupRequest body, HttpServletRequest request) {
        var accountId = accountService.getCurrentAccount().getId();
        return companyService.lookupTaxCode(body.taxCode(), accountId + ":" + request.getRemoteAddr(), accountId);
    }

    public record TaxLookupRequest(@NotBlank @Size(max = 14) String taxCode) {}
}
