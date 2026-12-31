package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.PortfolioHistory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/v1/trades/hsbc")
public class PortfolioHistoryController {
    private final PortfolioDailySnapshotService service;

    public PortfolioHistoryController(PortfolioDailySnapshotService service) {
        this.service = service;
    }

    @GetMapping("/holdings/history")
    public PortfolioHistory history(Principal principal) {
        return service.history(principal.getName());
    }
}
