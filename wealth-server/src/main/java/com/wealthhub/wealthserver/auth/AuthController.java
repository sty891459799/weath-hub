package com.wealthhub.wealthserver.auth;

import com.wealthhub.wealthserver.auth.dto.LoginRequest;
import com.wealthhub.wealthserver.auth.service.AuthService;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    record LoginError(int code, String message) {}

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest input) {
        try {
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.login(input));
        } catch (AuthenticationServiceException ex) {
            return ResponseEntity.status(503).body(new LoginError(503, "登录服务暂不可用，请稍后再试。"));
        } catch (AuthenticationException ex) {
            // 保持 HTTP 401，同时返回 JSON。统一提示，避免泄露某个账号是否存在。
            return ResponseEntity.status(401).body(new LoginError(401, "账号或密码错误，或账号不可用。"));
        }
    }

    @GetMapping("/me")
    public Map<String, String> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("username", authService.currentUsername(jwt));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@AuthenticationPrincipal Jwt jwt) {
        authService.logout(jwt);
    }
}
