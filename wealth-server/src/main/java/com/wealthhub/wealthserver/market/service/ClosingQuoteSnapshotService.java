package com.wealthhub.wealthserver.market.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

@Service
public class ClosingQuoteSnapshotService {
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final System.Logger LOG = System.getLogger(ClosingQuoteSnapshotService.class.getName());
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

    private static LocalDate cutoff() {
        return ClosingQuotesService.closingCutoff(ZonedDateTime.now(NEW_YORK).minusMinutes(30));
    }

    public boolean needsCatchUp() {
        var published = store.publishedDate();
        return published == null || cutoff().isAfter(published);
    }

    public void refresh() {
        var cutoff = cutoff();
        var published = store.publishedDate();
        var calendar = provider.getQuotes(List.of("SPY"), cutoff).get("SPY");
        if (calendar == null || calendar.date().isAfter(cutoff)) {
            LOG.log(System.Logger.Level.WARNING, "Cannot confirm a US trading session through {0}", cutoff);
            return;
        }
        var target = calendar.date();
        if (published != null && target.isBefore(published)) return;
        if (target.equals(published) && target.isBefore(cutoff)) return;
        var required = store.heldSymbols(target);
        if (required.isEmpty()) return;

        var missing = new TreeSet<>(required);
        missing.removeAll(store.storedSymbols(target));
        provider.getQuotes(missing, target).forEach((symbol, quote) -> {
            if (target.equals(quote.date())) store.save(symbol, target, quote.close(), quote.change());
        });
        missing.removeAll(store.storedSymbols(target));
        if (missing.isEmpty()) {
            store.publish(target);
        } else {
            LOG.log(System.Logger.Level.WARNING, "Closing quotes pending for {0}: {1}", target, missing);
        }
    }
}
