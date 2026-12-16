package com.wealthhub.wealthserver.auth.dto;

import jakarta.validation.constraints.*;

// 只接收三个字段，客户端不能指定 id、启用状态或权限。
public record RegisterRequest(@NotBlank @Size(max = 64) String username,
                    @NotBlank @Email @Size(max = 254) String email,
                    @NotBlank @Size(min = 8, max = 72) String password) {
    public RegisterRequest {
        username = username == null ? null : username.strip();
        email = email == null ? null : email.strip();
    }
}
