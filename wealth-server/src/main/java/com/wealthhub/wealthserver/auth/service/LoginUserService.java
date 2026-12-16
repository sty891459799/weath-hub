package com.wealthhub.wealthserver.auth.service;

import com.wealthhub.wealthserver.user.SysUserMapper;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.userdetails.*;
import org.springframework.stereotype.Service;

// Spring Security 通过这个标准接口获取账号，再由认证提供者核对密码。
@Service
@Profile("dev")
public class LoginUserService implements UserDetailsService {
    private final SysUserMapper sysUserMapper;

    public LoginUserService(SysUserMapper sysUserMapper) {
        this.sysUserMapper = sysUserMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        var account = sysUserMapper.findByUsername(username);
        if (account == null) throw new UsernameNotFoundException("账号或密码错误");
        return User.withUsername(account.getUsername())
            .password(account.getPasswordHash())
            .disabled(!Boolean.TRUE.equals(account.getEnabled()))
            .roles("USER").build();
    }
}
