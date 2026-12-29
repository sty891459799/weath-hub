package com.wealthhub.wealthserver.market;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/market")
public class HistoryController {
    private final ObjectMapper json;
    private final String apiKey;
    private final String python;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public HistoryController(ObjectMapper json,
            @Value("${TWELVE_DATA_API_KEY:}") String apiKey,
            @Value("${WEALTH_MARKET_PYTHON:}") String python) {
        this.json = json;
        this.apiKey = apiKey;
        var localPython = Path.of(".venv", "Scripts", "python.exe");
        this.python = !python.isBlank() ? python
                : Files.isRegularFile(localPython) ? localPython.toAbsolutePath().toString() : "python";
    }

    record Point(String date, BigDecimal value, BigDecimal open, BigDecimal high, BigDecimal low,
                 BigDecimal close, BigDecimal volume) {}

    @GetMapping("/history")
    List<Point> history(@RequestParam String symbol, @RequestParam(defaultValue = "22") int limit,
                        @RequestParam(required = false) LocalDate before)
            throws InterruptedException {
        if (!symbol.matches("[A-Z][A-Z0-9.]{0,11}|[0-9]{6}\\.FUND") || limit < 1 || limit > 5000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "标的或查询范围无效。");
        }
        try {
            if (symbol.endsWith(".FUND")) return fund(symbol.substring(0, 6), limit);
            if (apiKey.isBlank()) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "请先配置 Twelve Data 密钥。");
            }
            var endDate = before == null ? "" : "&end_date=" + before.minusDays(1) + "%2023:59:59";
            var request = HttpRequest.newBuilder(URI.create("https://api.twelvedata.com/time_series?symbol="
                    + symbol + "&interval=1day&adjust=splits&outputsize=" + limit + endDate))
                    .timeout(Duration.ofSeconds(10)).header("Authorization", "apikey " + apiKey).build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 429) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "行情额度已达上限，请稍后重试。");
            }
            if (response.statusCode() != 200) throw unavailable();
            var body = json.readTree(response.body());
            var values = body.path("values");
            if (!values.isArray()) throw unavailable();
            var points = parseBars(values);
            return before == null ? points : points.stream()
                    .filter(point -> LocalDate.parse(point.date()).isBefore(before)).toList();
        } catch (IOException | java.time.format.DateTimeParseException | IllegalArgumentException ex) {
            throw unavailable();
        }
    }

    static List<Point> parseBars(JsonNode values) {
        var points = new ArrayList<Point>();
        for (JsonNode row : values) {
            var close = new BigDecimal(row.path("close").asText());
            var volume = row.path("volume");
            points.add(new Point(LocalDate.parse(row.path("datetime").asText()).toString(), close,
                    new BigDecimal(row.path("open").asText()), new BigDecimal(row.path("high").asText()),
                    new BigDecimal(row.path("low").asText()), close,
                    volume.isMissingNode() || volume.isNull() ? null : new BigDecimal(volume.asText())));
        }
        points.sort(Comparator.comparing(Point::date));
        return points;
    }
    private List<Point> fund(String symbol, int limit) throws IOException, InterruptedException {
        var output = Files.createTempFile("wealth-nav-", ".json");
        try {
            var process = new ProcessBuilder(python, "scripts/fund_nav.py", symbol, String.valueOf(limit))
                    .redirectOutput(output.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try {
                if (!process.waitFor(12, TimeUnit.SECONDS) || process.exitValue() != 0) throw unavailable();
                return json.readValue(output.toFile(), json.getTypeFactory().constructCollectionType(List.class, Point.class));
            } finally {
                if (process.isAlive()) process.destroyForcibly().waitFor();
            }
        } finally {
            Files.deleteIfExists(output);
        }
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> handle(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "数据源暂不可用，或当前套餐不支持该标的。");
    }
}
