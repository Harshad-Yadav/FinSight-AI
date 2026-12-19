package com.finsight.security;

import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

public final class CurrentUser {
    private CurrentUser() {}
    public static UUID id(Jwt jwt) {
        try { return UUID.fromString(jwt.getSubject()); }
        catch (RuntimeException exception) { throw new IllegalStateException("Authenticated principal has an invalid subject"); }
    }
}
