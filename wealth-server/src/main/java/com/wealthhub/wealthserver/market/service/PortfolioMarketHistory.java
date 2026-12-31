package com.wealthhub.wealthserver.market.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.TreeMap;
import java.util.Map;

@Service
public class PortfolioMarketHistory {
    private static final System.Logger LOG = System.getLogger(PortfolioMarketHistory.class.getName());
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper json;
    private final ClosingQuoteMapper quotes;
    private final String apiKey;
    private final Map<String, SplitCache> splitCache = new HashMap<>();
    private Instant retryAfter = Instant.EPOCH;

    public PortfolioMarketHistory(ObjectMapper json, ClosingQuoteMapper quotes,
                                  @Value("${TWELVE_DATA_API_KEY:}") String apiKey) {
        this.json = json;
        this.quotes = quotes;
        this.apiKey = apiKey;
    }

    public void backfill(String symbol, LocalDate from, LocalDate to) {
        if (from.isAfter(to)) return;
        for (LocalDate start = from; !start.isAfter(to); ) {
            LocalDate end = start.plusYears(4).minusDays(1);
            if (end.isAfter(to)) end = to;
            var response = fetch("time_series?interval=1day&adjust=none&outputsize=5000", symbol, start, end);
            if (response == null || !response.path("values").isArray()) return;
            var rows = new ArrayList<ClosingQuoteMapper.PublishedQuote>();
            for (var value : response.path("values")) {
                var date = LocalDate.parse(value.path("datetime").asText());
                var close = new BigDecimal(value.path("close").asText());
                if (!date.isBefore(start) && !date.isAfter(end) && close.signum() > 0) {
                    rows.add(new ClosingQuoteMapper.PublishedQuote(symbol, date, close, null));
                }
            }
            for (int offset = 0; offset < rows.size(); offset += 250) {
                quotes.insertHistory(rows.subList(offset, Math.min(offset + 250, rows.size())));
            }
            start = end.plusDays(1);
        }
    }

    public Map<LocalDate, BigDecimal> cachedSplits(String symbol, LocalDate from, LocalDate to) {
        if (from.isAfter(to)) return Map.of();
        var cached = splitCache.get(symbol);
        return cached != null && !from.isBefore(cached.from()) && !to.isAfter(cached.to())
                ? cached.ratios() : null;
    }

    public Map<LocalDate, BigDecimal> splits(String symbol, LocalDate from, LocalDate to) {
        if (from.isAfter(to)) return Map.of();
        var cached = splitCache.get(symbol);
        if (cached != null && !from.isBefore(cached.from()) && !to.isAfter(cached.to())
                && Instant.now().isBefore(cached.expires())) {
            return cached.ratios();
        }
        var response = fetch("splits?format=JSON", symbol, from, to);
        if (response == null || !response.path("splits").isArray()) {
            return cacheSplits(symbol, from, to, inferSplits(symbol, from, to));
        }
        var ratios = new HashMap<LocalDate, BigDecimal>();
        for (var split : response.path("splits")) {
            var date = LocalDate.parse(split.path("date").asText());
            if (date.isBefore(from) || date.isAfter(to)) continue;
            var before = new BigDecimal(split.path("from_factor").asText());
            var after = new BigDecimal(split.path("to_factor").asText());
            if (before.signum() <= 0 || after.signum() <= 0) return null;
            ratios.merge(date, before.divide(after, MathContext.DECIMAL128), BigDecimal::multiply);
        }
        return cacheSplits(symbol, from, to, ratios);
    }

    private Map<LocalDate, BigDecimal> cacheSplits(String symbol, LocalDate from, LocalDate to,
                                                  Map<LocalDate, BigDecimal> ratios) {
        if (ratios == null) return null;
        if (splitCache.size() >= 2048) splitCache.clear();
        var values = Map.copyOf(ratios);
        splitCache.put(symbol, new SplitCache(from, to, Instant.now().plus(Duration.ofHours(6)), values));
        return values;
    }

    private Map<LocalDate, BigDecimal> inferSplits(String symbol, LocalDate from, LocalDate to) {
        LocalDate baseline = from.minusDays(1);
        var raw = quotes.history(symbol, baseline, to);
        if (raw.isEmpty() || raw.getFirst().date().isAfter(baseline)) {
            LOG.log(System.Logger.Level.INFO,
                    "Portfolio split check {0}: missing raw baseline {1}; first raw date={2}",
                    symbol, baseline, raw.isEmpty() ? "none" : raw.getFirst().date());
            return null;
        }

        var adjusted = new TreeMap<LocalDate, BigDecimal>();
        for (LocalDate start = baseline; !start.isAfter(to); ) {
            var end = start.plusYears(4).minusDays(1);
            if (end.isAfter(to)) end = to;
            var response = fetch("time_series?interval=1day&adjust=splits&outputsize=5000", symbol, start, end);
            if (response == null || !response.path("values").isArray()) {
                LOG.log(System.Logger.Level.INFO,
                        "Portfolio split check {0}: adjusted history unavailable for {1} through {2}", symbol, start, end);
                return null;
            }
            for (var row : response.path("values")) {
                var day = LocalDate.parse(row.path("datetime").asText());
                if (!day.isBefore(start) && !day.isAfter(end)) {
                    adjusted.put(day, new BigDecimal(row.path("close").asText()));
                }
            }
            start = end.plusDays(1);
        }
        var ratios = splitRatios(raw, adjusted);
        if (ratios == null) {
            LOG.log(System.Logger.Level.INFO,
                    "Portfolio split check {0}: dates or price ratios could not be verified for {1} through {2}; raw rows={3}, adjusted rows={4}",
                    symbol, baseline, to, raw.size(), adjusted.size());
        }
        return ratios;
    }

    static Map<LocalDate, BigDecimal> splitRatios(
            java.util.List<ClosingQuoteMapper.PublishedQuote> raw, Map<LocalDate, BigDecimal> adjusted) {
        if (raw.size() != adjusted.size()) return null;
        var ratios = new HashMap<LocalDate, BigDecimal>();
        BigDecimal previous = null;
        for (var row : raw) {
            var close = adjusted.get(row.date());
            if (close == null || close.signum() <= 0 || row.closePrice().signum() <= 0) return null;
            var factor = close.divide(row.closePrice(), MathContext.DECIMAL128);
            if (previous != null) {
                var change = factor.divide(previous, MathContext.DECIMAL128);
                if (change.subtract(BigDecimal.ONE).abs().compareTo(new BigDecimal("0.001")) > 0) {
                    var ratio = normalizeSplitRatio(change);
                    if (ratio == null) return null;
                    ratios.put(row.date(), ratio);
                }
            }
            previous = factor;
        }
        return ratios;
    }

    private static BigDecimal normalizeSplitRatio(BigDecimal change) {
        for (int denominator = 1; denominator <= 100; denominator++) {
            var divisor = BigDecimal.valueOf(denominator);
            var numerator = change.multiply(divisor).setScale(0, java.math.RoundingMode.HALF_EVEN);
            if (numerator.signum() <= 0) continue;
            var ratio = numerator.divide(divisor, MathContext.DECIMAL128);
            if (ratio.divide(change, MathContext.DECIMAL128).subtract(BigDecimal.ONE).abs()
                    .compareTo(new BigDecimal("0.00005")) <= 0) return ratio;
        }
        return null;
    }

    private JsonNode fetch(String endpoint, String symbol, LocalDate from, LocalDate to) {
        if (apiKey.isBlank() || !symbol.matches("[A-Z][A-Z0-9.]{0,15}") || Instant.now().isBefore(retryAfter)) return null;
        var uri = URI.create("https://api.twelvedata.com/" + endpoint + "&symbol=" + symbol
                + "&start_date=" + from + "&end_date=" + to + (endpoint.startsWith("time_series") ? "%2023:59:59" : ""));
        var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
                .header("Authorization", "apikey " + apiKey).build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOG.log(System.Logger.Level.INFO, "Portfolio market request {0} {1}: HTTP {2}",
                        symbol, endpoint, response.statusCode());
            }
            if (response.statusCode() == 429) {
                retryAfter = Instant.now().plusSeconds(65);
                return null;
            }
            if (response.statusCode() != 200) return null;
            var body = json.readTree(response.body());
            if (body.has("code")) {
                LOG.log(System.Logger.Level.INFO, "Portfolio market request {0} {1}: provider code {2}",
                        symbol, endpoint, body.path("code").asInt());
            }
            if (body.path("code").asInt() == 429) retryAfter = Instant.now().plusSeconds(65);
            return body;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return null;
        } catch (IOException error) {
            LOG.log(System.Logger.Level.WARNING, "Portfolio market history unavailable for " + symbol);
            return null;
        }
    }

    private record SplitCache(LocalDate from, LocalDate to, Instant expires, Map<LocalDate, BigDecimal> ratios) {}
}
