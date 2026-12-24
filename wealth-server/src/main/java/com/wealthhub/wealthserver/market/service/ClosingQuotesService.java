package com.wealthhub.wealthserver.market.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class ClosingQuotesService {
    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final int CACHE_SIZE = 4096;
    private final LinkedHashMap<String, CachedQuote> cache = new LinkedHashMap<>(128, 0.75f, true);
    private final ReentrantLock refreshLock = new ReentrantLock();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper json;
    private final String apiKey;
    private final int batchSize;
    private Instant retryAfter = Instant.EPOCH;

    public ClosingQuotesService(ObjectMapper json, @Value("${TWELVE_DATA_API_KEY:}") String apiKey,
                                @Value("${WEALTH_QUOTES_BATCH_SIZE:8}") int batchSize) {
        this.json = json;
        this.apiKey = apiKey;
        this.batchSize = Math.clamp(batchSize, 1, 40);
    }

    public Map<String, ClosingQuote> getQuotes(Collection<String> symbols, LocalDate cutoff) {
        var needed = new ArrayList<String>();
        var results = new LinkedHashMap<String, ClosingQuote>();
        var now = ZonedDateTime.now(NEW_YORK);
        for (String symbol : symbols) {
            var entry = cached(symbol);
            if (entry != null && entry.quote() != null) results.put(symbol, entry.quote());
            if (entry == null || !entry.cutoff().equals(cutoff) || !entry.expires().isAfter(now.toInstant())) {
                if (symbol.matches("[A-Z][A-Z0-9.]{0,15}")) needed.add(symbol);
            }
        }
        if (apiKey.isBlank() || needed.isEmpty() || !refreshLock.tryLock()) return results;
        try {
            if (Instant.now().isBefore(retryAfter)) return results;
            needed.sort(Comparator.comparing(results::containsKey));
            Instant deadline = Instant.now().plusSeconds(6);
            for (int start = 0; start < needed.size(); start += batchSize) {
                var remaining = Duration.between(Instant.now(), deadline);
                if (remaining.isNegative() || remaining.isZero()) break;
                var batch = needed.subList(start, Math.min(start + batchSize, needed.size()));
                if (!fetch(batch, cutoff, remaining, results)) break;
            }
        } finally {
            refreshLock.unlock();
        }
        return results;
    }

    private boolean fetch(List<String> symbols, LocalDate cutoff, Duration timeout, Map<String, ClosingQuote> results) {
        var uri = URI.create("https://api.twelvedata.com/time_series?interval=1day&outputsize=2&adjust=none"
                + "&end_date=" + cutoff + "%2023:59:59&symbol=" + String.join(",", symbols));
        try {
            var request = HttpRequest.newBuilder(uri).timeout(timeout)
                    .header("Authorization", "apikey " + apiKey).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                if (response.statusCode() == 429) retryAfter = Instant.now().plusSeconds(60);
                defer(symbols, cutoff);
                return false;
            }
            var body = json.readTree(response.body());
            boolean limited = body.path("code").asInt() == 429;
            for (var symbol : symbols) {
                var item = body.has("values") || (symbols.size() == 1 && body.has("status")) ? body : body.path(symbol);
                var quote = parse(item.path("values"), cutoff);
                limited |= item.path("code").asInt() == 429;
                if (quote != null) {
                    results.put(symbol, quote);
                    remember(symbol, quote, cutoff, Duration.ofMinutes(15));
                } else {
                    remember(symbol, results.get(symbol), cutoff, Duration.ofMinutes(1));
                }
            }
            if (limited) retryAfter = Instant.now().plusSeconds(60);
            return !limited;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return false;
        } catch (IOException | RuntimeException error) {
            defer(symbols, cutoff);
            return false;
        }
    }

    static LocalDate closingCutoff(ZonedDateTime now) {
        var date = now.getHour() >= 16 ? now.toLocalDate() : now.toLocalDate().minusDays(1);
        return switch (date.getDayOfWeek()) {
            case SATURDAY -> date.minusDays(1);
            case SUNDAY -> date.minusDays(2);
            default -> date;
        };
    }

    private void defer(List<String> symbols, LocalDate cutoff) {
        for (String symbol : symbols) {
            var entry = cached(symbol);
            remember(symbol, entry == null ? null : entry.quote(), cutoff, Duration.ofMinutes(1));
        }
    }

    private synchronized CachedQuote cached(String symbol) {
        return cache.get(symbol);
    }

    private synchronized void remember(String symbol, ClosingQuote quote, LocalDate cutoff, Duration duration) {
        cache.put(symbol, new CachedQuote(quote, cutoff, Instant.now().plus(duration)));
        while (cache.size() > CACHE_SIZE) cache.pollFirstEntry();
    }

    private ClosingQuote parse(JsonNode values, LocalDate cutoff) {
        var bars = new ArrayList<Bar>();
        for (JsonNode value : values) {
            try {
                var date = LocalDate.parse(value.path("datetime").asText());
                var close = new BigDecimal(value.path("close").asText());
                if (!date.isAfter(cutoff) && close.signum() > 0) bars.add(new Bar(date, close));
            } catch (IllegalArgumentException | java.time.format.DateTimeParseException ignored) {
                // Skip malformed bars and keep any usable close.
            }
        }
        bars.sort(Comparator.comparing(Bar::date).reversed());
        if (bars.isEmpty()) return null;
        var latest = bars.getFirst();
        var change = bars.size() == 1 ? null : latest.close()
                .divide(bars.get(1).close(), 12, RoundingMode.HALF_EVEN).subtract(BigDecimal.ONE);
        return new ClosingQuote(latest.date(), latest.close(), change);
    }

    private record CachedQuote(ClosingQuote quote, LocalDate cutoff, Instant expires) {}
    private record Bar(LocalDate date, BigDecimal close) {}
    public record ClosingQuote(LocalDate date, BigDecimal close, BigDecimal change) {}
}
