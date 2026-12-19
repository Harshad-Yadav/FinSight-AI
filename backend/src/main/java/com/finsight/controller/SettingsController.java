package com.finsight.controller;

import com.finsight.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {
    private final JdbcTemplate jdbc;
    public SettingsController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping("/preferences")
    Preferences get(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt) {
        return jdbc.queryForObject("SELECT theme,locale,currency,timezone FROM user_preferences WHERE user_id=?",
                (rs, row) -> new Preferences(rs.getString("theme"),rs.getString("locale"),rs.getString("currency").trim(),rs.getString("timezone")),CurrentUser.id(jwt));
    }

    @PutMapping("/preferences")
    Preferences update(@org.springframework.security.core.annotation.AuthenticationPrincipal Jwt jwt,@Valid @RequestBody PreferenceRequest request) {
        UUID user=CurrentUser.id(jwt);
        int changed=jdbc.update("UPDATE user_preferences SET theme=?,updated_at=now() WHERE user_id=?",request.theme().toUpperCase(java.util.Locale.ROOT),user);
        if(changed==0)throw new IllegalArgumentException("Preferences not found.");
        return get(jwt);
    }

    public record PreferenceRequest(@jakarta.validation.constraints.NotBlank @Pattern(regexp="LIGHT|DARK|SYSTEM",flags=Pattern.Flag.CASE_INSENSITIVE) String theme) {}
    public record Preferences(String theme,String locale,String currency,String timezone) {}
}
