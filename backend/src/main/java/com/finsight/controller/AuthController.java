package com.finsight.controller;

import com.finsight.security.RequestRateLimiter;
import com.finsight.service.AuthService;
import com.finsight.service.AuthService.UserProfile;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final RequestRateLimiter limiter;
    private final boolean secureCookie;

    public AuthController(AuthService auth, RequestRateLimiter limiter, @Value("${finsight.jwt.secure-cookie}") boolean secureCookie) {
        this.auth = auth; this.limiter = limiter; this.secureCookie = secureCookie;
    }

    @PostMapping("/register")
    public ResponseEntity<UserProfile> register(@Valid @RequestBody RegisterRequest request) {
        var user = auth.register(request.email(), request.password(), request.displayName());
        return ResponseEntity.status(201).body(user);
    }

    @PostMapping("/login")
    public ResponseEntity<UserProfile> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        limiter.check(servletRequest);
        var result = auth.login(request.email(), request.password());
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, sessionCookie(result.token(), result.lifetime()).toString()).body(result.user());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, sessionCookie("", Duration.ZERO).toString()).build();
    }

    @GetMapping("/me")
    public UserProfile me(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt principal) { return auth.profile(principal); }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody EmailRequest request, HttpServletRequest servletRequest) {
        limiter.check(servletRequest);
        auth.beginPasswordReset(request.email());
        return ResponseEntity.accepted().body(new MessageResponse("If an account exists, a reset link will be sent shortly."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        auth.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.ok(new MessageResponse("Password updated. You can now sign in."));
    }

    private ResponseCookie sessionCookie(String value, Duration maxAge) {
        return ResponseCookie.from(auth.cookieName(), value).httpOnly(true).secure(secureCookie).sameSite("Strict").path("/api").maxAge(maxAge).build();
    }

    public record RegisterRequest(@Email @NotBlank @Size(max=320) String email, @NotBlank @Size(min=6, max=72) String password, @NotBlank @Size(min=2, max=120) String displayName) {}
    public record LoginRequest(@Email @NotBlank @Size(max=320) String email, @NotBlank @Size(max=72) String password) {}
    public record EmailRequest(@Email @NotBlank @Size(max=320) String email) {}
    public record ResetPasswordRequest(@NotBlank String token, @NotBlank @Size(min=12, max=72) String newPassword) {}
    public record MessageResponse(String message) {}
}
