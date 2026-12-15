package com.wealthhub.wealthserver.auth;

import java.time.Instant;
import java.util.UUID;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthenticationManager manager;
    private final JwtEncoder encoder;
    private final JwtConfig tokens;

    public AuthController(AuthenticationManager manager, JwtEncoder encoder, JwtConfig tokens) {
        this.manager = manager;
        this.encoder = encoder;
        this.tokens = tokens;
    }

    record Login(@NotBlank String username, @NotBlank String password) {}
    record LoginError(int code, String message) {}
    record Result(String accessToken, String tokenType, long expiresIn, String username) {}

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody Login input) {
        try {
            var auth = manager.authenticate(UsernamePasswordAuthenticationToken
                .unauthenticated(input.username(), input.password()));
            // 签名确保内容没有被改动。JWT 可被解码，不能放密码或银行数据。
            var now = Instant.now();
            var claims = JwtClaimsSet.builder().issuer(JwtConfig.ISSUER)
                .subject(auth.getName()).id(UUID.randomUUID().toString())
                .issuedAt(now).expiresAt(now.plusSeconds(JwtConfig.TTL)).build();
            var header = JwsHeader.with(MacAlgorithm.HS256).build();
            String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Result(token, "Bearer", JwtConfig.TTL, auth.getName()));
        } catch (AuthenticationServiceException ex) {
            return ResponseEntity.status(503).body(new LoginError(503, "登录服务暂不可用，请稍后再试。"));
        } catch (AuthenticationException ex) {
            // 保持 HTTP 401，同时返回 JSON。统一提示，避免泄露某个账号是否存在。
            return ResponseEntity.status(401).body(new LoginError(401, "账号或密码错误，或账号不可用。"));
        }
    }

    @GetMapping("/me")
    public Map<String, String> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("username", jwt.getSubject());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Jwt jwt) {
        tokens.revoke(jwt);
    }
}
