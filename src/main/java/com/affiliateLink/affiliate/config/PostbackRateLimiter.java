package com.affiliateLink.affiliate.config;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

public class PostbackRateLimiter {
    private static final long WINDOW_SECONDS = 60;
    private final int limit;
    private final Clock clock;
    private final Map<Long, Window> windows = new HashMap<>();

    private record Window(long expiresAt, int used) {}

    public PostbackRateLimiter(int limit) {
        this(limit, Clock.systemUTC());
    }

    PostbackRateLimiter(int limit, Clock clock) {
        if (limit < 1) {
            throw new IllegalArgumentException("La limite de postbacks doit être positive");
        }
        this.limit = limit;
        this.clock = clock;
    }

    // Zero means accepted. A positive result is the number of seconds before retrying.
    public synchronized long acquire(Long advertiserId) {
        long now = clock.instant().getEpochSecond();
        windows.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
        Window window = windows.getOrDefault(advertiserId, new Window(now + WINDOW_SECONDS, 0));
        if (window.used() >= limit) {
            return window.expiresAt() - now;
        }
        windows.put(advertiserId, new Window(window.expiresAt(), window.used() + 1));
        return 0;
    }
}
