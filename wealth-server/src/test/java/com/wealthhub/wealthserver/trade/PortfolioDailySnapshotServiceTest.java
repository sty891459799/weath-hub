package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.market.service.ClosingQuoteMapper;
import com.wealthhub.wealthserver.market.service.PortfolioMarketHistory;
import com.wealthhub.wealthserver.trade.PortfolioDailySnapshotMapper.Snapshot;
import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PortfolioDailySnapshotServiceTest {
    private static final long USER = 7;
    private static final LocalDate FIRST = LocalDate.of(2026, 1, 20);
    private static final LocalDate SPLIT = FIRST.plusDays(1);
    private static final LocalDate SELL = FIRST.plusDays(2);

    private final HsbcTradeMapper trades = mock(HsbcTradeMapper.class);
    private final HsbcTradeService users = mock(HsbcTradeService.class);
    private final PortfolioDailySnapshotMapper snapshots = mock(PortfolioDailySnapshotMapper.class);
    private final ClosingQuoteMapper quotes = mock(ClosingQuoteMapper.class);
    private final PortfolioMarketHistory market = mock(PortfolioMarketHistory.class);
    private final TransactionTemplate transaction = mock(TransactionTemplate.class);
    private final PortfolioDailySnapshotService service =
            new PortfolioDailySnapshotService(users, trades, snapshots, quotes, market, transaction);
    private final AtomicReference<List<Snapshot>> saved = new AtomicReference<>(List.of());

    private void prepare(List<ImportedTrade> ledger, List<ClosingQuoteMapper.PublishedQuote> prices) {
        when(users.userId("demo")).thenReturn(USER);
        when(snapshots.userIds()).thenReturn(List.of(USER));
        when(trades.list(USER)).thenReturn(ledger);
        when(snapshots.list(USER)).thenAnswer(ignored -> saved.get());
        when(quotes.publishedDate()).thenReturn(SELL);
        when(quotes.history("SPY", FIRST, SELL)).thenReturn(List.of(
                quote("SPY", FIRST, "600"), quote("SPY", SPLIT, "601"), quote("SPY", SELL, "602")));
        when(quotes.history("DEMO", FIRST, SELL)).thenReturn(prices);
        when(market.splits("DEMO", SPLIT, SELL)).thenReturn(Map.of(SPLIT, new BigDecimal("2")));
        doAnswer(call -> {
            Consumer<TransactionStatus> work = call.getArgument(0);
            work.accept(mock(TransactionStatus.class));
            return null;
        }).when(transaction).executeWithoutResult(any());
        doAnswer(call -> {
            List<Snapshot> batch = call.getArgument(1);
            var combined = new ArrayList<>(saved.get());
            batch.forEach(row -> {
                combined.removeIf(old -> old.snapshotDate().equals(row.snapshotDate()));
                combined.add(row);
            });
            saved.set(List.copyOf(combined));
            return null;
        }).when(snapshots).save(eq(USER), anyList());
    }

    @Test
    void startsAtFirstBuyAndKeepsRealizedGainAfterSplitAndClose() {
        prepare(List.of(trade(FIRST.minusDays(1), "SELL", 1, "100"),
                        trade(FIRST, "BUY", 2, "200"), trade(SELL, "SELL", 4, "240")),
                List.of(quote("DEMO", FIRST, "100"), quote("DEMO", SPLIT, "50"), quote("DEMO", SELL, "60")));
        service.reconcile();

        var history = service.history("demo");
        assertEquals(FIRST, history.start());
        assertEquals(3, history.points().size());
        assertEquals(2, history.trades().size());
        assertValue("200", history.points().get(1).marketValue());
        assertValue("0", history.points().get(1).tradingPnl());
        assertValue("0", history.points().getLast().marketValue());
        assertValue("40", history.points().getLast().tradingPnl());
        assertValue("0", history.points().getLast().unrealizedPnl());

        clearInvocations(snapshots);
        service.reconcile();
        verify(snapshots, never()).save(anyLong(), anyList());
    }

    @Test
    void missingCloseIsNotTreatedAsZero() {
        prepare(List.of(trade(FIRST, "BUY", 2, "200")),
                List.of(quote("DEMO", FIRST, "100"), quote("DEMO", SELL, "60")));
        service.reconcile();

        var history = service.history("demo");
        assertNull(history.points().get(1).marketValue());
        assertNull(history.points().get(1).tradingPnl());
        assertValue("240", history.points().getLast().marketValue());
        verify(market).backfill("DEMO", SPLIT, SPLIT);
    }

    @Test
    void staleHistoryIsHiddenAfterLedgerChangesUntilRebuilt() {
        var buy = trade(FIRST, "BUY", 2, "200");
        prepare(List.of(buy),
                List.of(quote("DEMO", FIRST, "100"), quote("DEMO", SPLIT, "50"), quote("DEMO", SELL, "60")));
        service.reconcile();
        when(trades.list(USER)).thenReturn(List.of(buy, trade(SELL, "BUY", 1, "60")));
        assertTrue(service.history("demo").points().isEmpty());
        service.reconcile();
        assertValue("300", service.history("demo").points().getLast().marketValue());
    }

    @Test
    void manualDeleteRebuildsOnlyOneUserWithoutProviderRequests() {
        var buy = trade(FIRST, "BUY", 2, "200");
        prepare(List.of(buy, trade(SELL, "BUY", 1, "60")),
                List.of(quote("DEMO", FIRST, "100"), quote("DEMO", SPLIT, "50"), quote("DEMO", SELL, "60")));
        service.reconcile();
        when(trades.list(USER)).thenReturn(List.of(buy));
        when(market.cachedSplits("DEMO", SPLIT, SELL)).thenReturn(Map.of(SPLIT, new BigDecimal("2")));
        clearInvocations(snapshots, market);

        service.afterManualDelete(new HsbcTradeService.ManualTradeDeleted(USER));

        verify(snapshots, never()).userIds();
        verify(market).cachedSplits("DEMO", SPLIT, SELL);
        verifyNoMoreInteractions(market);
        assertValue("240", service.history("demo").points().getLast().marketValue());
    }

    private static ImportedTrade trade(LocalDate day, String side, int quantity, String total) {
        return new ImportedTrade("DEMO", side, day, day, "100", quantity, total, "HSBC:" + day, null, "PDF");
    }

    private static ClosingQuoteMapper.PublishedQuote quote(String symbol, LocalDate day, String value) {
        return new ClosingQuoteMapper.PublishedQuote(symbol, day, new BigDecimal(value), null);
    }

    private static void assertValue(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }
}
