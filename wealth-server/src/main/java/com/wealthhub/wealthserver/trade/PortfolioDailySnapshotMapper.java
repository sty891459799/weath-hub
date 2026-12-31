package com.wealthhub.wealthserver.trade;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface PortfolioDailySnapshotMapper {
    @Select("""
            SELECT DISTINCT user_id FROM hsbc_trade
            UNION SELECT DISTINCT user_id FROM portfolio_daily_snapshot
            """)
    List<Long> userIds();

    @Select("""
            SELECT snapshot_date AS snapshotDate, market_value AS marketValue,
                   realized_pnl AS realizedPnl, unrealized_pnl AS unrealizedPnl,
                   ledger_version AS ledgerVersion
            FROM portfolio_daily_snapshot WHERE user_id = #{userId}
            ORDER BY snapshot_date
            """)
    List<Snapshot> list(long userId);

    @Insert("""
            <script>
            INSERT INTO portfolio_daily_snapshot
                (user_id, snapshot_date, market_value, realized_pnl, unrealized_pnl, ledger_version, calculated_at_utc)
            VALUES
            <foreach collection="rows" item="row" separator=",">
                (#{userId}, #{row.snapshotDate}, #{row.marketValue}, #{row.realizedPnl},
                 #{row.unrealizedPnl}, #{row.ledgerVersion}, UTC_TIMESTAMP(3))
            </foreach>
            AS incoming ON DUPLICATE KEY UPDATE market_value = incoming.market_value,
                realized_pnl = incoming.realized_pnl, unrealized_pnl = incoming.unrealized_pnl,
                ledger_version = incoming.ledger_version, calculated_at_utc = incoming.calculated_at_utc
            </script>
            """)
    void save(long userId, List<Snapshot> rows);

    @Delete("DELETE FROM portfolio_daily_snapshot WHERE user_id = #{userId}")
    void clear(long userId);

    @Delete("DELETE FROM portfolio_daily_snapshot WHERE user_id = #{userId} AND snapshot_date < #{start}")
    void deleteBefore(long userId, LocalDate start);

    record Snapshot(LocalDate snapshotDate, BigDecimal marketValue, BigDecimal realizedPnl,
                    BigDecimal unrealizedPnl, String ledgerVersion) {
        boolean complete() {
            return marketValue != null && realizedPnl != null && unrealizedPnl != null;
        }
    }
}
