package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.market.service.ClosingQuotesService;
import com.wealthhub.wealthserver.market.service.ClosingQuoteSnapshotService;
import com.wealthhub.wealthserver.market.service.StockSearchService;
import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class StockHoldingsService {
    private final HsbcTradeService trades;
    private final ClosingQuoteSnapshotService quotes;

    private final StockSearchService directory;

    public StockHoldingsService(HsbcTradeService trades, ClosingQuoteSnapshotService quotes, StockSearchService directory) {
        this.trades = trades;
        this.quotes = quotes;
        this.directory = directory;
    }

    public PortfolioSnapshot snapshot(String username) {
        var rows = list(username);
        var symbols = rows.stream().filter(row -> row.quantity() != null && row.quantity() > 0)
                .map(Holding::symbol).toList();
        return new PortfolioSnapshot(rows, quotes.read(symbols),
                directory.namesFor(rows.stream().map(Holding::symbol).toList()));
    }

    public List<Holding> list(String username) {
        var bySymbol = new TreeMap<String, List<ImportedTrade>>();
        for (var row : trades.list(username)) {
            bySymbol.computeIfAbsent(row.symbol(), symbol -> new ArrayList<>()).add(row);
        }
        return bySymbol.values().stream().map(StockHoldingsService::calculate).toList();
    }

    private static Holding calculate(List<ImportedTrade> rows) {
        rows.sort(Comparator.comparing(ImportedTrade::tradeDate).thenComparing(ImportedTrade::sourceRef));
        var directions = new HashMap<LocalDate, String>();
        var endOfDay = new TreeMap<LocalDate, Long>();
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;
        long quantity = 0;
        boolean complete = true;
        for (var row : rows) {
            boolean buy = "BUY".equals(row.side());
            String previousSide = directions.putIfAbsent(row.tradeDate(), row.side());
            if (previousSide != null && !previousSide.equals(row.side())) complete = false;
            endOfDay.merge(row.tradeDate(), buy ? (long) row.quantity() : -(long) row.quantity(), Long::sum);
            var amount = new BigDecimal(row.settlementAmount()).abs();
            if (buy) {
                quantity += row.quantity();
                cost = cost.add(amount);
            } else {
                if (quantity < row.quantity()) complete = false;
                if (complete) {
                    var released = quantity == row.quantity() ? cost
                            : cost.multiply(BigDecimal.valueOf(row.quantity()))
                                  .divide(BigDecimal.valueOf(quantity), 12, RoundingMode.HALF_EVEN);
                    cost = cost.subtract(released);
                    realized = realized.add(amount.subtract(released));
                }
                quantity -= row.quantity();
            }
        }
        long dayBalance = 0;
        boolean quantityKnown = true;
        for (long change : endOfDay.values()) {
            dayBalance += change;
            if (dayBalance < 0) quantityKnown = false;
        }
        var average = complete && quantity > 0
                ? cost.divide(BigDecimal.valueOf(quantity), 12, RoundingMode.HALF_EVEN) : null;
        return new Holding(rows.getFirst().symbol(), quantityKnown ? quantity : null,
                complete ? cost.toPlainString() : null, average == null ? null : average.toPlainString(),
                complete ? realized.toPlainString() : null);
    }

    public record Holding(String symbol, Long quantity, String cost, String averageCost, String realizedPnl) {}
    public record PortfolioSnapshot(List<Holding> holdings, Map<String, ClosingQuotesService.ClosingQuote> quotes,
                                    Map<String, String> names) {}
}
