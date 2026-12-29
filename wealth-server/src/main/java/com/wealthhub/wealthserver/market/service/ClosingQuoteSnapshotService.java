package com.wealthhub.wealthserver.market.service;

import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;

@Service
public class ClosingQuoteSnapshotService {
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private final ClosingQuoteMapper store;
    private final ClosingQuotesService provider;

    public ClosingQuoteSnapshotService(ClosingQuoteMapper store, ClosingQuotesService provider) {
        this.store = store;
        this.provider = provider;
    }

    public Map<String, ClosingQuotesService.ClosingQuote> read(Collection<String> symbols) {
        var result = new LinkedHashMap<String, ClosingQuotesService.ClosingQuote>();
        if (symbols.isEmpty()) return result;
        var wanted = new HashSet<>(symbols);
        for (var quote : store.published()) {
            if (wanted.contains(quote.symbol())) {
                result.put(quote.symbol(), new ClosingQuotesService.ClosingQuote(
                        quote.date(), quote.closePrice(), quote.priceChange()));
            }
        }
        return result;
    }

    public void refresh() {
        var now = ZonedDateTime.now(NEW_YORK);
        var target = ClosingQuotesService.closingCutoff(now.minusMinutes(30));
        var required = store.heldSymbols(target);
        if (required.isEmpty()) return;

        var missing = new TreeSet<>(required);
        missing.removeAll(store.storedSymbols(target));
        var seenDates = new TreeSet<java.time.LocalDate>();
        seenDates.add(target);
        provider.getQuotes(missing, target).forEach((symbol, quote) -> {
            store.save(symbol, quote.date(), quote.close(), quote.change());
            seenDates.add(quote.date());
        });
        var published = store.publishedDate();
        for (var date : seenDates.descendingSet()) {
            if (published != null && date.isBefore(published)) break;
            if (new HashSet<>(store.storedSymbols(date)).containsAll(required)) {
                store.publish(date);
                break;
            }
        }
    }
}
