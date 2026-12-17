package com.wealthhub.wealthserver.market;

import com.wealthhub.wealthserver.market.service.StockSearchService;
import com.wealthhub.wealthserver.market.service.IndexSearchService;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/market")
public class StockSearchController {
    private final StockSearchService service;
    private final IndexSearchService indices;

    public StockSearchController(StockSearchService service, IndexSearchService indices) {
        this.service = service;
        this.indices = indices;
    }

    @GetMapping("/stocks/search")
    public StockSearchService.Results search(@RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "stock") String type) {
        return switch (type) {
            case "stock" -> service.search(q);
            case "index" -> indices.search(q);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不支持的搜索类型");
        };
    }
}

