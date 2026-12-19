package com.finsight.service;

import com.finsight.security.CurrentUser;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@Service
public class AuthService {
    private static final List<String[]> DEFAULT_CATEGORIES = List.of(
        new String[]{"Food", "EXPENSE"}, new String[]{"Shopping", "EXPENSE"}, new String[]{"Transportation", "EXPENSE"},
        new String[]{"Entertainment", "EXPENSE"}, new String[]{"Healthcare", "EXPENSE"}, new String[]{"Education", "EXPENSE"},
        new String[]{"Utilities", "EXPENSE"}, new String[]{"Rent", "EXPENSE"}, new String[]{"Travel", "EXPENSE"},
        new String[]{"Other", "BOTH"}, new String[]{"Salary", "INCOME"}
    );
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwtEncoder;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String issuer;
    private final String cookieName;
    private final Duration tokenLifetime;
    private final String mailFrom;
    private final String resetBaseUrl;

    public AuthService(JdbcTemplate jdbc, PasswordEncoder passwords, JwtEncoder jwtEncoder,
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${finsight.jwt.issuer}") String issuer,
            @Value("${finsight.jwt.cookie-name}") String cookieName,
            @Value("${finsight.jwt.lifetime}") Duration tokenLifetime,
            @Value("${finsight.mail.from}") String mailFrom,
            @Value("${finsight.mail.reset-base-url}") String resetBaseUrl) {
        this.jdbc = jdbc; this.passwords = passwords; this.jwtEncoder = jwtEncoder; this.mailSender = mailSender;
        this.issuer = issuer; this.cookieName = cookieName; this.tokenLifetime = tokenLifetime; this.mailFrom = mailFrom; this.resetBaseUrl = resetBaseUrl;
    }

    @Transactional
    public UserProfile register(String emailInput, String password, String displayName) {
        String email = emailInput.trim().toLowerCase(java.util.Locale.ROOT);
        validatePassword(password);
        UUID userId = UUID.randomUUID();
        try {
            jdbc.update("INSERT INTO users(id,email,password_hash,display_name) VALUES (?,?,?,?)", userId, email, passwords.encode(password), displayName.trim());
        } catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }
        jdbc.update("INSERT INTO user_preferences(user_id) VALUES (?)", userId);
        for (String[] category : DEFAULT_CATEGORIES) {
            jdbc.update("INSERT INTO categories(user_id,name,kind,is_system) VALUES (?,?,?,true)", userId, category[0], category[1]);
        }
        return profile(userId);
    }

    public LoginResult login(String emailInput, String password) {
        String email = emailInput.trim().toLowerCase(java.util.Locale.ROOT);
        var rows = jdbc.query("SELECT id,password_hash,display_name,role,enabled FROM users WHERE email=?", (rs, row) ->
            Map.of("id", rs.getObject("id", UUID.class), "hash", rs.getString("password_hash"), "name", rs.getString("display_name"), "role", rs.getString("role"), "enabled", rs.getBoolean("enabled")), email);
        if (rows.isEmpty() || !passwords.matches(password, (String) rows.getFirst().get("hash")) || !Boolean.TRUE.equals(rows.getFirst().get("enabled"))) {
            throw new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
        }
        UUID userId = (UUID) rows.getFirst().get("id");
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(issuer).subject(userId.toString()).issuedAt(now).expiresAt(now.plus(tokenLifetime))
            .claim("email", email).claim("role", rows.getFirst().get("role")).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(org.springframework.security.oauth2.jwt.JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new LoginResult(profile(userId), token, tokenLifetime);
    }

    public UserProfile profile(Jwt principal) { return profile(CurrentUser.id(principal)); }

    public UserProfile profile(UUID userId) {
        return jdbc.queryForObject("SELECT id,email,display_name,role,created_at FROM users WHERE id=?", (rs, row) ->
            new UserProfile(rs.getObject("id", UUID.class), rs.getString("email"), rs.getString("display_name"), rs.getString("role"), rs.getTimestamp("created_at").toInstant()), userId);
    }

    public void beginPasswordReset(String emailInput) {
        String email = emailInput.trim().toLowerCase(java.util.Locale.ROOT);
        var userIds = jdbc.query("SELECT id FROM users WHERE email=? AND enabled=true", (rs, row) -> rs.getObject(1, UUID.class), email);
        if (userIds.isEmpty()) return;
        String token = randomToken();
        String hash = sha256(token);
        UUID userId = userIds.getFirst();
        jdbc.update("UPDATE password_reset_tokens SET consumed_at=now() WHERE user_id=? AND consumed_at IS NULL", userId);
        jdbc.update("INSERT INTO password_reset_tokens(user_id,token_hash,expires_at) VALUES (?,?,?)", userId, hash, java.sql.Timestamp.from(Instant.now().plus(Duration.ofMinutes(30))));
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) throw new IllegalStateException("Password reset mail is not configured. Set SMTP_HOST and try again.");
        var message = new SimpleMailMessage();
        message.setFrom(mailFrom); message.setTo(email); message.setSubject("Reset your FinSight AI password");
        message.setText("Use this link within 30 minutes to set a new password:\n" + resetBaseUrl + "?token=" + token + "\n\nIf you did not request this, you can ignore this message.");
        sender.send(message);
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        validatePassword(newPassword);
        String hash = sha256(token);
        var userIds = jdbc.query("SELECT user_id FROM password_reset_tokens WHERE token_hash=? AND consumed_at IS NULL AND expires_at>now()", (rs, row) -> rs.getObject(1, UUID.class), hash);
        if (userIds.isEmpty()) throw new IllegalArgumentException("This reset link is invalid or expired.");
        UUID userId = userIds.getFirst();
        jdbc.update("UPDATE users SET password_hash=?,updated_at=now() WHERE id=?", passwords.encode(newPassword), userId);
        jdbc.update("UPDATE password_reset_tokens SET consumed_at=now() WHERE token_hash=?", hash);
        jdbc.update("UPDATE password_reset_tokens SET consumed_at=now() WHERE user_id=? AND consumed_at IS NULL", userId);
    }

    public String cookieName() { return cookieName; }
    public Duration tokenLifetime() { return tokenLifetime; }

    private void validatePassword(String password) {
        if (password == null || password.length() < 6 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("Password must be at least 12 characters and at most 72 UTF-8 bytes.");
        }
    }

    private String randomToken() {
        byte[] bytes = new byte[32]; secureRandom.nextBytes(bytes); return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String sha256(String value) {
        try { return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception exception) { throw new IllegalStateException(exception); }
    }

    public record UserProfile(UUID id, String email, String displayName, String role, Instant createdAt) {}
    public record LoginResult(UserProfile user, String token, Duration lifetime) {}
}
