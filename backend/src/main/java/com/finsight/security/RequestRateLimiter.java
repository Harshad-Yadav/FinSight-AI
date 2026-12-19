package com.finsight.security;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.TOO_MANY_REQUESTS;

@Component
public class RequestRateLimiter {
    private static final int LIMIT = 10;
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void check(HttpServletRequest request) {
        String key = request.getRemoteAddr() + ":" + request.getRequestURI();
        Instant now = Instant.now();
        Window window = windows.compute(key, (ignored, current) -> current == null || current.started().plus(WINDOW).isBefore(now)
            ? new Window(now, 1) : new Window(current.started(), current.count() + 1));
        if (window.count() > LIMIT) throw new ResponseStatusException(TOO_MANY_REQUESTS, "Too many attempts. Try again shortly.");
        if (windows.size() > 20_000) windows.entrySet().removeIf(entry -> entry.getValue().started().plus(WINDOW.multipliedBy(2)).isBefore(now));
    }

    private record Window(Instant started, int count) {}
}
