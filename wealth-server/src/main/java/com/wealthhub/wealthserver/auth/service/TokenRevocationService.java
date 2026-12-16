package com.wealthhub.wealthserver.auth.service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Profile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

// 退出和验签共用同一份撤销记录。独立管理，避免验签配置反向依赖 AuthService。
@Service
@Profile("dev")
public class TokenRevocationService {
    private final ConcurrentHashMap<String, Instant> revoked = new ConcurrentHashMap<>();

    public boolean isRevoked(String id) {
        return revoked.containsKey(id);
    }

    public void revoke(Jwt jwt) {
        var now = Instant.now();
        revoked.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
        revoked.put(jwt.getId(), jwt.getExpiresAt());
    }
}
