package com.wealthhub.wealthserver.account;

import com.wealthhub.wealthserver.account.dto.CashBalanceRequest;
import java.math.BigDecimal;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/asset-accounts/portfolio/cash-balance")
public class CashController {
    private final CashService cash;

    public CashController(CashService cash) {
        this.cash = cash;
    }

    @GetMapping
    public Map<String, String> read(Principal principal) {
        return Map.of("amount", cash.read(principal.getName()).toPlainString());
    }

    @PutMapping
    public Map<String, String> save(Principal principal, @RequestBody CashBalanceRequest request) {
        var input = request.amount();
        if (input == null || input.isBlank()) {
            input = "0";
        }
        if (!input.matches("[0-9]{1,12}(\\.[0-9]{1,2})?")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请输入有效的美元金额，最多两位小数。");
        }
        var amount = new BigDecimal(input).setScale(2);
        return Map.of("amount", cash.save(principal.getName(), amount).toPlainString());
    }
}
