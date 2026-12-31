package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.ImportedTradePage;
import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import com.wealthhub.wealthserver.trade.dto.ManualTradeRequest;
import com.wealthhub.wealthserver.trade.dto.StatementPreview;
import com.wealthhub.wealthserver.trade.dto.StatementPreview.Row;
import com.wealthhub.wealthserver.user.SysUserMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.LinkedHashSet;

@Service
public class HsbcTradeService {
    private final HsbcTradeMapper trades;
    private final SysUserMapper users;
    private final ApplicationEventPublisher events;

    public HsbcTradeService(HsbcTradeMapper trades, SysUserMapper users, ApplicationEventPublisher events) {
        this.trades = trades;
        this.users = users;
        this.events = events;
    }

    @Transactional
    public ImportResult save(String username, List<Row> rows) {
        if (rows == null || rows.isEmpty() || rows.size() > 5000 || rows.stream().anyMatch(row -> !valid(row))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return saveRows(username, rows, "PDF");
    }

    public StatementPreview checkPreview(String username, StatementPreview preview) {
        if (preview.rows().isEmpty()) return preview;
        var refs = preview.rows().stream().map(Row::sourceRef).distinct().toList();
        var existing = new HashMap<String, Row>();
        long userId = userId(username);
        for (int start = 0; start < refs.size(); start += 1000) {
            for (Row row : trades.findByRefs(userId, refs.subList(start, Math.min(start + 1000, refs.size())))) {
                existing.put(row.sourceRef(), row);
            }
        }
        var duplicates = new LinkedHashSet<String>();
        var conflicts = new LinkedHashSet<String>();
        for (Row row : preview.rows()) {
            Row saved = existing.get(row.sourceRef());
            if (saved == null) continue;
            if (sameTrade(saved, row)) duplicates.add(row.sourceRef());
            else conflicts.add(row.sourceRef());
        }
        duplicates.removeAll(conflicts);
        return new StatementPreview(preview.rows(), preview.skipped(), preview.status(), preview.dividends(),
                preview.fees(), preview.otherNonTrades(), preview.unsupported(), List.copyOf(duplicates), List.copyOf(conflicts));
    }

    @Transactional
    public ImportResult saveManual(String username, ManualTradeRequest request) {
        if (request == null || request.requestId() == null || !decimal(request.price(), false)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var amount = new BigDecimal(request.price()).multiply(BigDecimal.valueOf(request.quantity()));
        var row = new Row(request.symbol(), request.side(), request.tradeDate(), request.tradeDate(),
                request.price(), request.quantity(), amount.toPlainString(), "MANUAL:" + request.requestId());
        if (!validFields(row)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return saveRows(username, List.of(row), "MANUAL");
    }

    private ImportResult saveRows(String username, List<Row> rows, String importSource) {
        long userId = userId(username);
        int inserted = 0;
        for (Row row : rows.stream().sorted(Comparator.comparing(Row::sourceRef)).toList()) {
            try {
                trades.insert(userId, row, importSource);
                inserted++;
            } catch (DuplicateKeyException duplicate) {
                Row existing = trades.findForUpdate(userId, row.sourceRef());
                if (!sameTrade(existing, row)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT);
                }
            }
        }
        if (inserted > 0) events.publishEvent(new TradesImported());
        return new ImportResult(inserted, rows.size() - inserted);
    }

    public record TradesImported() {}

    public record ManualTradeDeleted(long userId) {}

    @Transactional
    public void deleteManual(String username, String sourceRef) {
        long id = userId(username);
        if (trades.deleteManual(id, sourceRef) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        events.publishEvent(new ManualTradeDeleted(id));
    }

    public List<ImportedTrade> list(String username) {
        return trades.list(userId(username));
    }

    public List<ImportedTrade> listBySymbol(String username, String symbol) {
        if (!symbol.matches("[A-Z][A-Z0-9.]{0,15}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return trades.listBySymbol(userId(username), symbol);
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public ImportedTradePage page(String username, String symbol, String side, java.time.LocalDate from,
                                  java.time.LocalDate to, int page, int size) {
        long id = userId(username);
        long total = trades.count(id, symbol, side, from, to);
        long offset = (page - 1L) * size;
        var items = offset < total ? trades.page(id, symbol, side, from, to, size, offset)
                : List.<ImportedTrade>of();
        return new ImportedTradePage(items, total, page, size);
    }

    long userId(String username) {
        var user = users.findByUsername(username);
        if (user == null || !Boolean.TRUE.equals(user.getEnabled())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return user.getId();
    }

    private static boolean valid(Row row) {
        return row != null && row.sourceRef() != null && row.sourceRef().matches("HSBC:[A-Z0-9-]{1,95}")
                && validFields(row);
    }

    private static boolean validFields(Row row) {
        if (row.symbol() == null || !row.symbol().matches("[A-Z][A-Z0-9.]{0,15}")
                || !("BUY".equals(row.side()) || "SELL".equals(row.side()))
                || row.quantity() <= 0 || row.tradeDate() == null || row.settlementDate() == null
                || row.settlementDate().isBefore(row.tradeDate())) return false;
        return decimal(row.price(), false) && decimal(row.settlementAmount(), true);
    }

    private static boolean decimal(String value, boolean signed) {
        if (value == null || !value.matches("-?[0-9]{1,14}(?:\\.[0-9]{1,10})?")) return false;
        return signed || new BigDecimal(value).signum() > 0;
    }

    private static boolean sameTrade(Row a, Row b) {
        return a != null && a.symbol().equals(b.symbol()) && a.side().equals(b.side())
                && a.tradeDate().equals(b.tradeDate()) && a.settlementDate().equals(b.settlementDate())
                && a.quantity() == b.quantity()
                && new BigDecimal(a.price()).compareTo(new BigDecimal(b.price())) == 0
                && new BigDecimal(a.settlementAmount()).compareTo(new BigDecimal(b.settlementAmount())) == 0;
    }

    public record ImportResult(int inserted, int duplicates) {}
}
