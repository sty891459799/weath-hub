package com.wealthhub.wealthserver.auth;

import com.wealthhub.wealthserver.auth.service.TokenRevocationService;
import java.time.Duration;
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
    public static final String ISSUER = "wealth-hub";
    public static final long TTL = Duration.ofHours(12).toSeconds();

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
    JwtDecoder decoder(SecretKey key, TokenRevocationService revocations) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(Duration.ZERO), new JwtIssuerValidator(ISSUER),
            (OAuth2TokenValidator<Jwt>) jwt -> jwt.getId() != null && jwt.getExpiresAt() != null
                && !revocations.isRevoked(jwt.getId()) ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"))));
        return decoder;
    }
}
