package com.wealthhub.wealthserver.account;

import com.wealthhub.wealthserver.user.SysUserMapper;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CashService {
    private final CashMapper cash;
    private final SysUserMapper users;

    public CashService(CashMapper cash, SysUserMapper users) {
        this.cash = cash;
        this.users = users;
    }

    public BigDecimal read(String username) {
        var amount = cash.find(ownerId(username));
        return amount == null ? BigDecimal.ZERO : amount;
    }

    public BigDecimal save(String username, BigDecimal amount) {
        cash.save(ownerId(username), amount);
        return amount;
    }

    private long ownerId(String username) {
        var user = users.findByUsername(username);
        if (user == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return user.getId();
    }
}
