package com.wealthhub.wealthserver.market.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PortfolioMarketHistoryTest {
    @Test
    void derivesSplitFromPriceFactorsWithoutTreatingMarketMovesAsSplits() {
        var before = LocalDate.of(2020, 8, 28);
        var after = before.plusDays(3);
        var later = after.plusDays(1);
        var result = PortfolioMarketHistory.splitRatios(
                List.of(quote(before, "499.24"), quote(after, "129.04"), quote(later, "134.18")),
                Map.of(before, new BigDecimal("124.81"), after, new BigDecimal("129.04"),
                        later, new BigDecimal("134.18")));

        assertEquals(1, result.size());
        assertEquals(0, new BigDecimal("4").compareTo(result.get(after)));
    }

    @Test
    void doesNotCompareSeriesWithMissingOrMismatchedDates() {
        var today = LocalDate.of(2026, 1, 20);
        assertNull(PortfolioMarketHistory.splitRatios(
                List.of(quote(today, "100"), quote(today.plusDays(1), "50")),
                Map.of(today, new BigDecimal("50"), today.plusDays(2), new BigDecimal("50"))));
    }

    private static ClosingQuoteMapper.PublishedQuote quote(LocalDate date, String close) {
        return new ClosingQuoteMapper.PublishedQuote("AAPL", date, new BigDecimal(close), null);
    }
}
