package com.wealthhub.wealthserver.market;

import com.wealthhub.wealthserver.market.service.StockSearchService;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/market")
public class StockSearchController {
    private final StockSearchService service;

    public StockSearchController(StockSearchService service) {
        this.service = service;
    }

    @GetMapping("/stocks/search")
    public StockSearchService.Results search(@RequestParam String q) {
        return service.search(q);
    }
}
