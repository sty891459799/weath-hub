package com.wealthhub.wealthserver.auth.service;

import com.wealthhub.wealthserver.auth.JwtConfig;
import com.wealthhub.wealthserver.auth.dto.LoginRequest;
import com.wealthhub.wealthserver.auth.dto.LoginResult;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
@Profile("dev")
public class AuthService {
    private final AuthenticationManager manager;
    private final JwtEncoder encoder;
    private final TokenRevocationService revocations;

    public AuthService(AuthenticationManager manager, JwtEncoder encoder, TokenRevocationService revocations) {
        this.manager = manager;
        this.encoder = encoder;
        this.revocations = revocations;
    }

    public LoginResult login(LoginRequest input) {
        // 认证失败时 Spring 会抛出异常，后续签发代码不会执行。
        var auth = manager.authenticate(UsernamePasswordAuthenticationToken
            .unauthenticated(input.username(), input.password()));
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(JwtConfig.ISSUER)
            .subject(auth.getName()).id(UUID.randomUUID().toString())
            .issuedAt(now).expiresAt(now.plusSeconds(JwtConfig.TTL)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResult(token, "Bearer", JwtConfig.TTL, auth.getName());
    }

    public String currentUsername(Jwt jwt) {
        return jwt.getSubject();
    }

    public void logout(Jwt jwt) {
        revocations.revoke(jwt);
    }
}
