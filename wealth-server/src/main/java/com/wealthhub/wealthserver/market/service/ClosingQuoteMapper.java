package com.wealthhub.wealthserver.market.service;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface ClosingQuoteMapper {
    @Select("""
            SELECT DISTINCT symbol FROM (
                SELECT symbol FROM hsbc_trade
                WHERE trade_date <= #{date}
                GROUP BY user_id, symbol
                HAVING SUM(CASE WHEN side = 'BUY' THEN quantity ELSE -quantity END) > 0
                    OR MAX(trade_date) = #{date}
            ) positions ORDER BY symbol
            """)
    List<String> heldSymbols(LocalDate date);

    @Select("SELECT symbol FROM closing_quote WHERE quote_date = #{date}")
    List<String> storedSymbols(LocalDate date);

    @Insert("""
            INSERT INTO closing_quote (quote_date, symbol, close_price, price_change)
            VALUES (#{date}, #{symbol}, #{close}, #{change}) AS incoming
            ON DUPLICATE KEY UPDATE close_price = incoming.close_price, price_change = incoming.price_change
            """)
    void save(String symbol, LocalDate date, BigDecimal close, BigDecimal change);

    @Insert("""
            INSERT INTO closing_quote_publication (id, quote_date) VALUES (1, #{date}) AS incoming
            ON DUPLICATE KEY UPDATE quote_date = GREATEST(COALESCE(closing_quote_publication.quote_date, incoming.quote_date),
                incoming.quote_date)
            """)
    void publish(LocalDate date);

    @Select("SELECT quote_date FROM closing_quote_publication WHERE id = 1")
    LocalDate publishedDate();

    @Select("""
            SELECT q.symbol, q.quote_date AS date, q.close_price AS closePrice, q.price_change AS priceChange
            FROM closing_quote q JOIN closing_quote_publication p ON p.id = 1 AND p.quote_date = q.quote_date
            """)
    List<PublishedQuote> published();

    @Insert("""
            INSERT INTO closing_quote_publication (id, refresh_run_count, last_refresh_started_at_utc)
            VALUES (1, 1, UTC_TIMESTAMP(3)) AS incoming
            ON DUPLICATE KEY UPDATE refresh_run_count = closing_quote_publication.refresh_run_count + 1,
                last_refresh_started_at_utc = GREATEST(
                COALESCE(closing_quote_publication.last_refresh_started_at_utc, incoming.last_refresh_started_at_utc),
                    incoming.last_refresh_started_at_utc)
            """)
    void recordRefreshStart();

    @Select("""
            SELECT symbol, quote_date AS date, close_price AS closePrice, price_change AS priceChange
            FROM closing_quote WHERE symbol = #{symbol} AND quote_date BETWEEN #{from} AND #{to}
            ORDER BY quote_date
            """)
    List<PublishedQuote> history(String symbol, LocalDate from, LocalDate to);

    @Insert("""
            <script>
            INSERT IGNORE INTO closing_quote (symbol, quote_date, close_price)
            VALUES
            <foreach collection="rows" item="row" separator=",">
              (#{row.symbol}, #{row.date}, #{row.closePrice})
            </foreach>
            </script>
            """)
    void insertHistory(List<PublishedQuote> rows);

    record PublishedQuote(String symbol, LocalDate date, BigDecimal closePrice, BigDecimal priceChange) {}
}
