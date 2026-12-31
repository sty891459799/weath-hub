package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.ImportedTradePage;
import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import com.wealthhub.wealthserver.trade.dto.StatementPreview;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.format.annotation.DateTimeFormat;
import java.util.List;
import java.security.Principal;

@RestController
@RequestMapping("/api/v1/trades/hsbc")
public class HsbcStatementController {
    private final HsbcStatementService service;

    private final HsbcTradeService trades;

    private final StockHoldingsService holdings;

    public HsbcStatementController(HsbcStatementService service, HsbcTradeService trades, StockHoldingsService holdings) {
        this.service = service;
        this.trades = trades;
        this.holdings = holdings;
    }

    @GetMapping("/holdings")
    public List<StockHoldingsService.Holding> holdings(Principal principal) {
        return holdings.list(principal.getName());
    }

    @GetMapping("/holdings/snapshot")
    public StockHoldingsService.PortfolioSnapshot portfolioSnapshot(Principal principal) {
        return holdings.snapshot(principal.getName());
    }

    @DeleteMapping("/manual")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteManual(Principal principal, @RequestParam String sourceRef) {
        trades.deleteManual(principal.getName(), sourceRef);
    }

    @PostMapping("/manual")
    public HsbcTradeService.ImportResult manual(Principal principal,
            @RequestBody com.wealthhub.wealthserver.trade.dto.ManualTradeRequest request) {
        return trades.saveManual(principal.getName(), request);
    }

    @PostMapping("/confirm")
    public HsbcTradeService.ImportResult confirm(Principal principal, @RequestBody List<StatementPreview.Row> rows) {
        return trades.save(principal.getName(), rows);
    }

    @GetMapping("/trades")
    public List<ImportedTrade> trades(Principal principal, @RequestParam(required = false) String symbol) {
        return symbol == null ? trades.list(principal.getName()) : trades.listBySymbol(principal.getName(), symbol);
    }

    @GetMapping("/trades/page")
    public ImportedTradePage page(
            Principal principal,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "") String symbol,
            @RequestParam(defaultValue = "") String side,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        String query = symbol.strip().toUpperCase(Locale.ROOT);
        if (page < 1 || size < 1 || size > 100 || query.length() > 16
                || !(side.isEmpty() || side.equals("BUY") || side.equals("SELL"))
                || (from != null && to != null && from.isAfter(to))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid trade filters or pagination");
        }
        return trades.page(principal.getName(), query, side, from, to, page, size);
    }

    @PostMapping(value = "/preview", consumes = "multipart/form-data")
    public StatementPreview preview(Principal principal, @RequestParam("file") MultipartFile file) {
        if (file.getSize() > 15L * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        }
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        try {
            return trades.checkPreview(principal.getName(), service.preview(file.getBytes()));
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY);
        }
    }
}
