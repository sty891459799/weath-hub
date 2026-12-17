package com.wealthhub.wealthserver.market.service;

import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class IndexSearchService {
    private record Index(String symbol, String name, String chineseName, String aliases) {
        boolean matches(String query) {
            return String.join(" ", symbol, name, chineseName, aliases)
                    .toLowerCase(Locale.ROOT).contains(query);
        }

        StockSearchService.Stock result() {
            return new StockSearchService.Stock(symbol, name, "", chineseName);
        }
    }

    private static final List<Index> DIRECTORY = List.of(
            new Index("SPX", "S&P 500", "标普 500 指数", "标普500"),
            new Index("IXIC", "Nasdaq Composite", "纳斯达克综合指数", "纳指 纳综"),
            new Index("NDX", "Nasdaq 100", "纳斯达克 100 指数", "纳指 纳指100 纳斯达克100"),
            new Index("DJI", "Dow Jones Industrial Average", "道琼斯工业平均指数", "道指"),
            new Index("000001.SH", "SSE Composite", "上证综合指数", "上证指数 上证综指 沪指"),
            new Index("399001.SZ", "Shenzhen Component", "深证成份指数", "深证成指 深成指"),
            new Index("000300.SH", "CSI 300", "沪深 300 指数", "沪深300"),
            new Index("HSI", "Hang Seng Index", "恒生指数", "恒指"),
            new Index("N225", "Nikkei 225", "日经 225 指数", "日经225"),
            new Index("FTSE", "FTSE 100", "富时 100 指数", "富时100"),
            new Index("DAX", "DAX", "德国 DAX 指数", "德国指数 DAX 40"),
            new Index("CAC40", "CAC 40", "法国 CAC 40 指数", "法国指数"));

    public StockSearchService.Results search(String query) {
        var keyword = query.strip().toLowerCase(Locale.ROOT);
        var items = DIRECTORY.stream()
                .filter(index -> index.matches(keyword))
                .map(Index::result)
                .toList();
        return new StockSearchService.Results(items, false);
    }
}
