package com.wealthhub.wealthserver.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.Customizer;
import org.springframework.http.HttpMethod;

@Configuration
@Profile("dev")
public class SecurityConfig {
    @Bean
    BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    // 只按用户名查库。密码校验及禁用状态检查交给 Spring Security。
    @Bean
    UserDetailsService users(JdbcClient jdbc) {
        return username -> jdbc.sql("""
                SELECT username, password_hash, enabled FROM sys_user
                WHERE username = :name
                """)
            .param("name", username)
            .query((rs, row) -> User.withUsername(rs.getString("username"))
                .password(rs.getString("password_hash"))
                .disabled(!rs.getBoolean("enabled"))
                .roles("USER").build())
            .optional()
            .orElseThrow(() -> new UsernameNotFoundException("账号或密码错误"));
    }

    @Bean
    AuthenticationManager manager(UserDetailsService users, BCryptPasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        return provider::authenticate;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        // 仅接受显式 Bearer 请求头，不使用浏览器自动携带的认证 Cookie。
        return http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .logout(logout -> logout.disable())
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults()))
            .build();
    }
}
