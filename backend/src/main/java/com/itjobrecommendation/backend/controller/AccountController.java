package com.itjobrecommendation.backend.controller;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.itjobrecommendation.backend.dto.AccountCreateDTO;
import com.itjobrecommendation.backend.dto.AccountLoginDTO;
import com.itjobrecommendation.backend.dto.AccountLoginResponseDTO;
import com.itjobrecommendation.backend.dto.AccountViewDTO;
import com.itjobrecommendation.backend.dto.EmailVerificationRequest;
import com.itjobrecommendation.backend.dto.PasswordResetConfirmRequest;
import com.itjobrecommendation.backend.dto.PasswordResetRequest;
import com.itjobrecommendation.backend.service.AccountService;
import com.itjobrecommendation.backend.service.PasswordResetService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AccountController {
    @Value("${app.auth.cookie-secure:true}")
    private boolean secureAuthCookie;

    @Value("${app.auth.cookie-same-site:Lax}")
    private String authCookieSameSite;

    private final AccountService accountService;
    private final PasswordResetService passwordResetService;

    @GetMapping("/admin/accounts")
    public ResponseEntity<Page<AccountViewDTO>> getAccounts(
            @RequestParam(required = false) UUID roleId,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 10, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(accountService.getAccounts(roleId, search, pageable));
    }

    @PostMapping("/admin/accounts/{id}/ban")
    public ResponseEntity<Void> banAccount(
            @PathVariable UUID id) {
        accountService.banAccount(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/accounts/register")
    public ResponseEntity<Void> register(@Valid @RequestBody AccountCreateDTO request) {
        accountService.create(request);
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    @PostMapping("/accounts/verify-email")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody EmailVerificationRequest request) {
        accountService.verifyEmail(request.token());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/accounts/login")
    public ResponseEntity<AccountLoginResponseDTO> login(@Valid @RequestBody AccountLoginDTO request) {
        AccountService.LoginResult result = accountService.login(request);
        ResponseCookie cookie = authCookie(result.accessToken(), result.response().getExpiresIn());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.response());
    }

    @PostMapping("/accounts/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, authCookie("", 0).toString())
                .build();
    }

    @PostMapping("/accounts/password-reset/request")
    public ResponseEntity<Void> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request) {
        passwordResetService.requestReset(request.email());
        return ResponseEntity.status(HttpStatus.ACCEPTED).build();
    }

    @PostMapping("/accounts/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        passwordResetService.confirmReset(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    private ResponseCookie authCookie(String token, long maxAgeSeconds) {
        return ResponseCookie.from("AUTH_TOKEN", token)
                .httpOnly(true)
                .secure(secureAuthCookie)
                .sameSite(authCookieSameSite)
                .path("/")
                .maxAge(maxAgeSeconds)
                .build();
    }
}
