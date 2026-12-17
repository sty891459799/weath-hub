# StockSearchService 源码讲义

完整源码与重点备注放在同一段 Java 代码中。建议从 `search()` 开始，依次看目录读取、中文联想、排序和 Logo。

```java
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
import org.springframework.context.annotation.Profile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
@Profile("dev")
public class StockSearchService {
    // record 自动生成构造器和 symbol() 等访问方法。四参构造器把 logoUrl 默认为 null。
    public record Stock(String symbol, String name, String exchange, String chineseName, String logoUrl) {
        public Stock(String symbol, String name, String exchange, String chineseName) {
            this(symbol, name, exchange, chineseName, null);
        }
    }
    public record Results(List<Stock> items, boolean partial) {}
    private record Hit(Stock stock, int rank) {}
    private record Directory(Map<String, Stock> stocks, Instant loaded) {}
    private static final Pattern HAN = Pattern.compile("\\p{IsHan}");
    private static final Set<String> TYPES = Set.of("Common Stock", "American Depositary Receipt",
            "Depositary Receipt", "REIT", "Preferred Stock", "Limited Partnership");
    private static final String STOCKS = "https://api.twelvedata.com/stocks?country=United%20States";
    private static final String CHINESE = "https://searchapi.eastmoney.com/api/suggest/get?type=14&count=40&input=";
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ObjectMapper json;
    // 目录存在 Java 服务端的内存里。volatile 让其他线程看到新目录引用。
    private volatile Directory directory = new Directory(Map.of(), Instant.EPOCH);
    private volatile CompletableFuture<Void> loading = CompletableFuture.completedFuture(null);
    private Instant nextAttempt = Instant.EPOCH;
    private static final System.Logger LOG = System.getLogger(StockSearchService.class.getName());

    private record Logo(String url, Instant expiry) {}
    private final LinkedHashMap<String, Logo> logos = new LinkedHashMap<>(128, 0.75f, true);
    private final String apiKey;
    private final Deque<Instant> logoRequests = new ArrayDeque<>();
    private final Set<String> logosInFlight = new HashSet<>();

    public StockSearchService(ObjectMapper json, @Value("${TWELVE_DATA_API_KEY:}") String apiKey) {
        this.apiKey = apiKey;
        this.json = json;
    }

    // Spring 容器初始化或刷新后会调用 warmUp。search() 也会主动调用它。
    @EventListener(ContextRefreshedEvent.class)
    // 同一实例上的锁让检查状态和提交下载任务连在一起，避免重复下载。
    public synchronized void warmUp() {
        if (!loading.isDone() || Instant.now().isBefore(nextAttempt)) return;
        nextAttempt = Instant.now().plusSeconds(60);
        // 后台下载 Twelve Data 的股票基础资料。当前请求可以继续读旧目录。
        loading = CompletableFuture.runAsync(() -> {
            try {
                var stocks = new HashMap<String, Stock>();
                for (var row : fetch(STOCKS, 25).path("data")) {
                    String symbol = row.path("symbol").asText("");
                    if (!symbol.matches("[A-Z][A-Z0-9.]{0,11}") || !TYPES.contains(row.path("type").asText(""))
                            || !"USD".equals(row.path("currency").asText(""))) continue;
                    stocks.put(symbol, new Stock(symbol, row.path("name").asText(), row.path("exchange").asText(), ""));
                }
                if (stocks.isEmpty()) throw new IOException("empty directory");
                // 完整目录建好后一次性替换，搜索线程可以继续使用先前取得的目录。
                directory = new Directory(Map.copyOf(stocks), Instant.now());
                synchronized (this) { nextAttempt = Instant.now().plus(Duration.ofDays(1)); }
            } catch (Exception ex) {
                LOG.log(System.Logger.Level.WARNING, "股票目录更新失败 " + ex.getClass().getSimpleName());
            }
        });
    }

    private JsonNode fetch(String url, int seconds) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(seconds)).build();
        // HttpClient.send 会等待 HTTP 响应。下面的 ObjectMapper 把响应字节解析成 JSON 树。
        var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        return json.readTree(response.body());
    }

    // Controller 把前端的搜索词交给这里，最终拿到候选列表和 partial 标记。
    public Results search(String query) {
        String q = query.strip().toUpperCase(Locale.ROOT);
        if (q.isEmpty() || q.length() > 80) return new Results(List.of(), false);
        warmUp();
        // 本次搜索固定使用这一份目录。首次下载尚未完成时，目录可能为空。
        var snapshot = directory;
        boolean partial = snapshot.loaded().plus(Duration.ofDays(1)).isBefore(Instant.now());
        Map<String, String> names = new HashMap<>();
        // 输入含汉字才查询东方财富。中文候选通过股票代码与主目录关联。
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
        // 先排序再尝试查首条结果的 Logo，其他结果也可以读取已有的 Logo 缓存。
        var matches = match(snapshot.stocks().values(), q, names);
        if (!matches.isEmpty()) {
            var symbol = matches.getFirst().symbol();
            if (symbol.equals(q) || q.length() >= 3) lookupLogo(symbol, symbol.equals(q));
        }
        return new Results(matches.stream().map(stock -> new Stock(stock.symbol(), stock.name(),
                stock.exchange(), stock.chineseName(), cachedLogo(stock.symbol()))).toList(), partial);
    }

    private synchronized String cachedLogo(String symbol) {
        var logo = logos.get(symbol);
        return logo != null && Instant.now().isBefore(logo.expiry()) ? logo.url() : null;
    }

    // 有 API Key 且满足全局 12 秒间隔和缓存条件时才发请求，网络等待在锁外。
    private void lookupLogo(String symbol, boolean exact) {
        synchronized (this) {
            var now = Instant.now();
            var cached = logos.get(symbol);
            logoRequests.removeIf(sent -> !sent.plusSeconds(60).isAfter(now));
            if (apiKey.isBlank() || logoRequests.size() >= (exact ? 5 : 3)
                    || (cached != null && now.isBefore(cached.expiry()))) return;
            if (!logosInFlight.add(symbol)) return;
            logoRequests.addLast(now);
        }
        String url = null;
        try {
            var request = HttpRequest.newBuilder(URI.create("https://api.twelvedata.com/logo?symbol=" + symbol))
                    .timeout(Duration.ofSeconds(4)).header("Authorization", "apikey " + apiKey).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() == 200) {
                var value = json.readTree(response.body()).path("url").asText("");
                var uri = URI.create(value);
                if ("https".equals(uri.getScheme()) && uri.getHost() != null) url = value;
            } else {
                LOG.log(System.Logger.Level.DEBUG, "Logo 查询 {0} 返回 HTTP {1}", symbol, response.statusCode());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException ex) {
            LOG.log(System.Logger.Level.DEBUG, "公司 Logo 暂不可用");
        } finally {
            synchronized (this) {
                logosInFlight.remove(symbol);
                logos.put(symbol, new Logo(url, Instant.now().plus(url == null ? Duration.ofSeconds(20) : Duration.ofDays(1))));
                if (logos.size() > 512) logos.pollFirstEntry();
            }
        }
    }

    static List<Stock> match(Collection<Stock> stocks, String q, Map<String,String> names) {
        var hits = new ArrayList<Hit>();
        for (var stock : stocks) {
            String code = stock.symbol();
            String name = stock.name().toUpperCase(Locale.ROOT);
            String cn = names.getOrDefault(code, "");
            // 等级越低越靠前。代码完全相同得 0。最后按等级排序，最多返回 15 条。
            int rank = code.equals(q) ? 0 : name.equals(q) || cn.equals(q) ? 1
                    : code.startsWith(q) ? 2 : name.startsWith(q) || cn.startsWith(q) ? 3
                    : code.contains(q) ? 4 : name.contains(q) || !cn.isEmpty() ? 5 : -1;
            if (rank >= 0) hits.add(new Hit(new Stock(code, stock.name(), stock.exchange(), cn), rank));
        }
        return hits.stream().sorted(Comparator.comparingInt(Hit::rank)
                .thenComparingInt(h -> h.rank == 3 ? h.stock.name.length() : h.stock.symbol.length()).thenComparing(h -> h.stock.symbol))
                .limit(15).map(Hit::stock).toList();
    }
}
```
