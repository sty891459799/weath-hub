package com.wealthhub.wealthserver.market.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ClosingQuoteSnapshotServiceTest {
    private final ClosingQuoteMapper store = mock(ClosingQuoteMapper.class);
    private final ClosingQuotesService provider = mock(ClosingQuotesService.class);
    private final ClosingQuoteSnapshotService service = new ClosingQuoteSnapshotService(store, provider);
    private final LocalDate session = LocalDate.now(ZoneId.of("America/New_York")).minusDays(3);

    @Test
    void skipsHoldingsFetchWhenCalendarReturnsAnAlreadyPublishedSession() {
        when(store.publishedDate()).thenReturn(session);
        when(provider.getQuotes(eq(List.of("SPY")), any())).thenReturn(Map.of("SPY", quote(session)));

        service.refresh();

        verify(store, never()).heldSymbols(any());
        verify(store, never()).publish(any());
    }

    @Test
    void retriesMissingSymbolsAndPublishesOnlyAfterTheSessionIsComplete() {
        when(store.publishedDate()).thenReturn(session.minusDays(1));
        when(provider.getQuotes(eq(List.of("SPY")), any())).thenReturn(Map.of("SPY", quote(session)));
        when(store.heldSymbols(session)).thenReturn(List.of("AAPL", "MSFT"));
        when(store.storedSymbols(session)).thenReturn(List.of("AAPL"), List.of("AAPL"),
                List.of("AAPL"), List.of("AAPL", "MSFT"));
        when(provider.getQuotes(Set.of("MSFT"), session))
                .thenReturn(Map.of("MSFT", quote(session.minusDays(1))))
                .thenReturn(Map.of("MSFT", quote(session)));

        service.refresh();
        verify(store, never()).publish(any());
        verify(store, never()).save(any(), any(), any(), any());

        service.refresh();
        verify(store).save("MSFT", session, BigDecimal.ONE, BigDecimal.ZERO);
        verify(store).publish(session);
    }

    private static ClosingQuotesService.ClosingQuote quote(LocalDate date) {
        return new ClosingQuotesService.ClosingQuote(date, BigDecimal.ONE, BigDecimal.ZERO);
    }
}
