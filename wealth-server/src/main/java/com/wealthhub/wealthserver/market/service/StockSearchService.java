package com.wealthhub.wealthserver.market.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class StockSearchService {
    public record Stock(String symbol, String name, String exchange, String chineseName) {}
    public record Results(List<Stock> items, boolean partial) {}
    private record Hit(Stock stock, int rank) {}
    private record Directory(Map<String, Stock> stocks, Instant loaded) {}
    private static final Pattern HAN = Pattern.compile("\\p{IsHan}");
    private static final Set<String> TYPES = Set.of("Common Stock", "American Depositary Receipt",
            "Depositary Receipt", "REIT", "Preferred Stock", "Limited Partnership");
    private static final String STOCKS = "https://api.twelvedata.com/stocks?country=United%20States";
    private static final String ETFS = "https://api.twelvedata.com/etf?country=United%20States";
    private volatile Map<String, String> etfNames = Map.of();
    private Instant nextEtfAttempt = Instant.EPOCH;

    private static final String CHINESE = "https://searchapi.eastmoney.com/api/suggest/get?type=14&count=40&input=";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper json;
    private volatile Directory directory = new Directory(Map.of(), Instant.EPOCH);
    private volatile CompletableFuture<Void> loading = CompletableFuture.completedFuture(null);
    private Instant nextAttempt = Instant.EPOCH;
    private static final System.Logger LOG = System.getLogger(StockSearchService.class.getName());

    private static final List<String> FEATURED = List.of("AAPL", "NVDA", "MSFT", "GOOGL", "AMZN", "META",
            "TSLA", "AMD", "AVGO", "NFLX", "ORCL", "TSM");
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("AAPL", "苹果公司"), Map.entry("NVDA", "英伟达"), Map.entry("MSFT", "微软"),
            Map.entry("GOOGL", "谷歌"), Map.entry("AMZN", "亚马逊"), Map.entry("META", "Meta Platforms"),
            Map.entry("TSLA", "特斯拉"), Map.entry("AMD", "超威半导体"), Map.entry("AVGO", "博通"),
            Map.entry("NFLX", "奈飞"), Map.entry("ORCL", "甲骨文"), Map.entry("TSM", "台积电"),
            Map.entry("COST", "好市多"), Map.entry("OXY", "西方石油"));

    public StockSearchService(ObjectMapper json) {
        this.json = json;
    }

    @EventListener(ContextRefreshedEvent.class)
    public synchronized void warmUp() {
        if (!loading.isDone() || Instant.now().isBefore(nextAttempt)) return;
        nextAttempt = Instant.now().plusSeconds(60);
        loading = CompletableFuture.runAsync(() -> {
            try {
                var stocks = new HashMap<String, Stock>();
                for (var row : fetch(STOCKS, 25).path("data")) {
                    String symbol = row.path("symbol").asText("");
                    if (!symbol.matches("[A-Z][A-Z0-9.]{0,11}") || !TYPES.contains(row.path("type").asText(""))
                            || !"USD".equals(row.path("currency").asText(""))) continue;
                    stocks.put(symbol, new Stock(symbol, row.path("name").asText(), row.path("exchange").asText(), LABELS.getOrDefault(symbol, "")));
                }
                if (stocks.isEmpty()) throw new IOException("empty directory");
                directory = new Directory(Map.copyOf(stocks), Instant.now());
                synchronized (this) { nextAttempt = Instant.now().plus(Duration.ofDays(1)); }
            } catch (Exception ex) {
                LOG.log(System.Logger.Level.WARNING, "股票目录更新失败 " + ex.getClass().getSimpleName());
            }
        });
    }

    @EventListener(ContextRefreshedEvent.class)
    public synchronized void warmEtfs() {
        if (Instant.now().isBefore(nextEtfAttempt)) return;
        nextEtfAttempt = Instant.now().plusSeconds(60);
        CompletableFuture.runAsync(() -> {
            try {
                var names = new HashMap<String, String>();
                for (var row : fetch(ETFS, 25).path("data")) {
                    String symbol = row.path("symbol").asText("");
                    String name = row.path("name").asText("");
                    if (symbol.matches("[A-Z][A-Z0-9.]{0,15}") && !name.isBlank()
                            && "USD".equals(row.path("currency").asText(""))) {
                        names.putIfAbsent(symbol, name);
                    }
                }
                if (names.isEmpty()) throw new IOException("empty ETF directory");
                etfNames = Map.copyOf(names);
                synchronized (this) { nextEtfAttempt = Instant.now().plus(Duration.ofDays(1)); }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (IOException | RuntimeException ex) {
                LOG.log(System.Logger.Level.WARNING, "ETF 目录更新失败 " + ex.getClass().getSimpleName());
            }
        });
    }

    public Map<String, String> namesFor(Collection<String> symbols) {
        if (symbols.isEmpty()) return Map.of();
        warmUp();
        warmEtfs();
        var stocks = directory.stocks();
        var etfs = etfNames;
        var names = new HashMap<String, String>();
        for (String symbol : symbols) {
            var stock = stocks.get(symbol);
            String name = "";
            if (stock != null) {
                name = !stock.chineseName().isBlank() ? stock.chineseName() : stock.name();
            }
            if (name.isBlank()) name = etfs.get(symbol);
            if (name != null && !name.isBlank()) names.put(symbol, name);
        }
        return names;
    }

    private JsonNode fetch(String url, int seconds) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(seconds)).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        return json.readTree(response.body());
    }

    public Results search(String query) {
        String q = query.strip().toUpperCase(Locale.ROOT);
        if (q.length() > 80) return new Results(List.of(), false);
        warmUp();
        var snapshot = directory;
        boolean partial = snapshot.loaded().plus(Duration.ofDays(1)).isBefore(Instant.now());
        if (q.isEmpty()) {
            var featured = FEATURED.stream().map(snapshot.stocks()::get).filter(Objects::nonNull).toList();
            return new Results(featured, partial);
        }
        Map<String, String> names = new HashMap<>();
        if (HAN.matcher(q).find()) {
            try {
                var rows = fetch(CHINESE + URLEncoder.encode(q, StandardCharsets.UTF_8), 4)
                        .path("QuotationCodeTable").path("Data");
                if (!rows.isArray() && !rows.isNull()) partial = true;
                for (var row : rows) {
                    if ("UsStock".equals(row.path("Classify").asText()))
                        names.putIfAbsent(row.path("Code").asText(), row.path("Name").asText());
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                partial = true;
            } catch (IOException | RuntimeException ex) {
                partial = true;
            }
        }
        return new Results(match(snapshot.stocks().values(), q, names), partial);
    }

    static List<Stock> match(Collection<Stock> stocks, String q, Map<String,String> names) {
        var hits = new ArrayList<Hit>();
        for (var stock : stocks) {
            String code = stock.symbol();
            String name = stock.name().toUpperCase(Locale.ROOT);
            String cn = stock.chineseName().toUpperCase(Locale.ROOT);
            int rank = code.equals(q) ? 0 : name.equals(q) || cn.equals(q) ? 1
                    : code.startsWith(q) ? 2 : name.startsWith(q) || cn.startsWith(q) ? 3
                    : code.contains(q) ? 4 : name.contains(q) || cn.contains(q) || names.containsKey(code) ? 5 : -1;
            if (rank >= 0) hits.add(new Hit(stock, rank));
        }
        return hits.stream().sorted(Comparator.comparingInt(Hit::rank)
                .thenComparingInt(h -> h.rank == 3 ? h.stock.name.length() : h.stock.symbol.length()).thenComparing(h -> h.stock.symbol))
                .limit(15).map(Hit::stock).toList();
    }
}


