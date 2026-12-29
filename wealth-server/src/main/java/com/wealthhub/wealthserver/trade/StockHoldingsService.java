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
        var groups = groupTrades(username);
        var rows = groups.values().stream().map(StockHoldingsService::calculate).toList();
        var published = quotes.read(groups.keySet());
        var dailyPnl = DailyStockPnl.calculate(groups, published);
        published.keySet().retainAll(rows.stream()
                .filter(row -> row.quantity() != null && row.quantity() > 0).map(Holding::symbol).toList());
        return new PortfolioSnapshot(rows, published, directory.namesFor(groups.keySet()), dailyPnl);
    }

    public List<Holding> list(String username) {
        return groupTrades(username).values().stream().map(StockHoldingsService::calculate).toList();
    }

    private Map<String, List<ImportedTrade>> groupTrades(String username) {
        var bySymbol = new TreeMap<String, List<ImportedTrade>>();
        for (var row : trades.list(username)) {
            bySymbol.computeIfAbsent(row.symbol(), symbol -> new ArrayList<>()).add(row);
        }
        return bySymbol;
    }

    private static Holding calculate(List<ImportedTrade> rows) {
        rows.sort(Comparator.comparing(ImportedTrade::tradeDate).thenComparing(ImportedTrade::sourceRef));
        var directions = new HashMap<LocalDate, String>();
        var endOfDay = new TreeMap<LocalDate, Long>();
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;
        long quantity = 0;
        long soldQuantity = 0;
        BigDecimal grossSales = BigDecimal.ZERO;
        long boughtQuantity = 0;
        BigDecimal grossBuys = BigDecimal.ZERO;
        boolean complete = true;
        for (var row : rows) {
            boolean buy = "BUY".equals(row.side());
            String previousSide = directions.putIfAbsent(row.tradeDate(), row.side());
            if (previousSide != null && !previousSide.equals(row.side())) complete = false;
            endOfDay.merge(row.tradeDate(), buy ? (long) row.quantity() : -(long) row.quantity(), Long::sum);
            var amount = new BigDecimal(row.settlementAmount()).abs();
            if (buy) {
                boughtQuantity += row.quantity();
                grossBuys = grossBuys.add(new BigDecimal(row.price()).multiply(BigDecimal.valueOf(row.quantity())));
                quantity += row.quantity();
                cost = cost.add(amount);
            } else {
                if (quantity < row.quantity()) complete = false;
                soldQuantity += row.quantity();
                grossSales = grossSales.add(new BigDecimal(row.price()).multiply(BigDecimal.valueOf(row.quantity())));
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
        var averageSale = soldQuantity > 0
                ? grossSales.divide(BigDecimal.valueOf(soldQuantity), 12, RoundingMode.HALF_EVEN) : null;
        var averageBuy = boughtQuantity > 0
                ? grossBuys.divide(BigDecimal.valueOf(boughtQuantity), 12, RoundingMode.HALF_EVEN) : null;
        return new Holding(rows.getFirst().symbol(), quantityKnown ? quantity : null,
                complete ? cost.toPlainString() : null, average == null ? null : average.toPlainString(),
                complete ? realized.toPlainString() : null,
                soldQuantity, averageSale == null ? null : averageSale.toPlainString(),
                averageBuy == null ? null : averageBuy.toPlainString());
    }

    public record Holding(String symbol, Long quantity, String cost, String averageCost, String realizedPnl,
                          long soldQuantity, String averageSalePrice, String averageBuyPrice) {}
    public record PortfolioSnapshot(List<Holding> holdings, Map<String, ClosingQuotesService.ClosingQuote> quotes,
                                    Map<String, String> names, DailyStockPnl dailyPnl) {}
}
