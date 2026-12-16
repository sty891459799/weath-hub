package com.wealthhub.wealthserver.auth;

import com.wealthhub.wealthserver.auth.dto.RegisterRequest;
import com.wealthhub.wealthserver.auth.service.RegistrationService;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/auth")
public class RegistrationController {
    // Spring 通过构造方法注入 RegistrationService，Controller 负责处理 HTTP 请求和响应。
    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    record Reply(int code, String message) {}

    @PostMapping("/register")
    public ResponseEntity<Reply> register(@Valid @RequestBody RegisterRequest input, BindingResult errors) {
        if (errors.hasFieldErrors("username")) return reply(400, "用户名不能为空且最多 64 个字符。");
        if (errors.hasFieldErrors("email")) return reply(400, "请填写有效的邮箱地址，最多 254 个字符。");
        // BCrypt 的上限按 UTF-8 字节计算，不对密码做 trim 或截断。
        if (errors.hasFieldErrors("password") || input.password().getBytes(StandardCharsets.UTF_8).length > 72)
            return reply(400, "密码至少 8 个字符，且不能超过 72 个 UTF-8 字节。");

        try {
            registrationService.register(input);
            return reply(201, "注册成功，请使用用户名登录。");
        } catch (DuplicateKeyException ex) {
            return reply(409, "用户名或邮箱已被使用。");
        } catch (DataAccessException ex) {
            return reply(503, "注册服务暂不可用，请稍后重试。");
        }
    }

    private ResponseEntity<Reply> reply(int code, String message) {
        return ResponseEntity.status(code).body(new Reply(code, message));
    }
}
