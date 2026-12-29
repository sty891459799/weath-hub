package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.market.service.ClosingQuotesService.ClosingQuote;
import com.wealthhub.wealthserver.trade.dto.ImportedTrade;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

record DailyStockPnl(LocalDate date, BigDecimal amount, BigDecimal rate) {
    static DailyStockPnl calculate(Map<String, List<ImportedTrade>> groups, Map<String, ClosingQuote> quotes) {
        var date = quotes.values().stream().map(ClosingQuote::date).max(LocalDate::compareTo).orElse(null);
        if (date == null) return new DailyStockPnl(null, null, null);
        var openingValue = BigDecimal.ZERO;
        var total = BigDecimal.ZERO;
        for (var entry : groups.entrySet()) {
            long opening = 0;
            long change = 0;
            var cashFlow = BigDecimal.ZERO;
            for (var row : entry.getValue()) {
                boolean buy = "BUY".equals(row.side());
                long shares = buy ? row.quantity() : -(long) row.quantity();
                if (row.tradeDate().isBefore(date)) opening += shares;
                else if (row.tradeDate().equals(date)) {
                    change += shares;
                    var amount = new BigDecimal(row.settlementAmount()).abs();
                    cashFlow = buy ? cashFlow.subtract(amount) : cashFlow.add(amount);
                }
            }
            long closing = opening + change;
            if (opening < 0 || closing < 0) return new DailyStockPnl(date, null, null);
            if (opening == 0 && closing == 0) {
                total = total.add(cashFlow);
                continue;
            }
            var quote = quotes.get(entry.getKey());
            if (quote == null || !date.equals(quote.date())) return new DailyStockPnl(date, null, null);
            var previousValue = BigDecimal.ZERO;
            if (opening > 0) {
                if (quote.change() == null || quote.change().compareTo(BigDecimal.ONE.negate()) <= 0) {
                    return new DailyStockPnl(date, null, null);
                }
                var previous = quote.close().divide(BigDecimal.ONE.add(quote.change()), 10, RoundingMode.HALF_EVEN);
                previousValue = previous.multiply(BigDecimal.valueOf(opening));
            }
            openingValue = openingValue.add(previousValue);
            total = total.add(quote.close().multiply(BigDecimal.valueOf(closing))).subtract(previousValue).add(cashFlow);
        }
        return new DailyStockPnl(date, total, openingValue.signum() == 0 ? null
                : total.divide(openingValue, 12, RoundingMode.HALF_EVEN));
    }
}
