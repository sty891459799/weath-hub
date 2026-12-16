package com.wealthhub.wealthserver.auth.service;

import com.wealthhub.wealthserver.auth.dto.RegisterRequest;
import com.wealthhub.wealthserver.user.SysUser;
import com.wealthhub.wealthserver.user.SysUserMapper;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@Profile("dev")
public class RegistrationService {
    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(SysUserMapper sysUserMapper, PasswordEncoder passwordEncoder) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public void register(RegisterRequest input) {
        // 从请求构建数据库实体。账号状态由服务端决定，密码只存哈希。
        var account = new SysUser();
        account.setUsername(input.username());
        account.setEmail(input.email());
        account.setPasswordHash(passwordEncoder.encode(input.password()));
        account.setEnabled(true);

        // insert 继承自 BaseMapper。唯一索引冲突会抛出异常，交给上层返回 HTTP 409。
        sysUserMapper.insert(account);
    }
}
