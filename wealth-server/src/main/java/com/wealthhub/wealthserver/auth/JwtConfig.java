package com.wealthhub.wealthserver.auth;

import java.time.Instant;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.security.NoSuchAlgorithmException;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@Configuration
@Profile("dev")
public class JwtConfig {
    static final String ISSUER = "wealth-hub";
    static final long TTL = 1800;
    private final ConcurrentHashMap<String, Instant> revoked = new ConcurrentHashMap<>();

    // 单机开发环境每次启动生成新密钥。重启时旧 JWT 和撤销记录一起失效。
    @Bean
    SecretKey signingKey() throws NoSuchAlgorithmException {
        var generator = KeyGenerator.getInstance("HmacSHA256");
        generator.init(256);
        return generator.generateKey();
    }

    @Bean
    JwtEncoder encoder(SecretKey key) {
        return NimbusJwtEncoder.withSecretKey(key).build();
    }

    @Bean
    JwtDecoder decoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(Duration.ZERO), new JwtIssuerValidator(ISSUER),
            (OAuth2TokenValidator<Jwt>) jwt -> jwt.getId() != null && jwt.getExpiresAt() != null
                && !revoked.containsKey(jwt.getId()) ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return decoder;
    }

    void revoke(Jwt jwt) {
        revoked.entrySet().removeIf(entry -> !entry.getValue().isAfter(Instant.now()));
        revoked.put(jwt.getId(), jwt.getExpiresAt());
    }
}
