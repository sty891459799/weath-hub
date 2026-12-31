package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import com.wealthhub.wealthserver.trade.dto.StatementPreview.Row;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface HsbcTradeMapper {
    @Delete("DELETE FROM hsbc_trade WHERE user_id = #{userId} AND source_ref = #{sourceRef} AND import_source = 'MANUAL'")
    int deleteManual(long userId, String sourceRef);

    String ROW_FIELDS = """
            symbol, side, trade_date AS tradeDate, settlement_date AS settlementDate,
            CAST(price AS CHAR) AS price, quantity, CAST(settlement_amount AS CHAR) AS settlementAmount,
            source_ref AS sourceRef
            """;

    String FILTERS = """
             FROM hsbc_trade WHERE user_id = #{userId}
             <if test="symbol != ''">AND LOCATE(#{symbol}, symbol) &gt; 0</if>
             <if test="side != ''">AND side = #{side}</if>
             <if test="from != null">AND trade_date &gt;= #{from}</if>
             <if test="to != null">AND trade_date &lt;= #{to}</if>
            """;

    String IMPORT_FIELDS = ", DATE_FORMAT(imported_at, '%Y-%m-%dT%H:%i:%sZ') AS importedAt, import_source AS importSource ";

    @Select("SELECT " + ROW_FIELDS + IMPORT_FIELDS + "FROM hsbc_trade WHERE user_id = #{userId} AND symbol = #{symbol} ORDER BY trade_date, source_ref")
    List<ImportedTrade> listBySymbol(long userId, String symbol);

    @Select("<script>SELECT COUNT(*) " + FILTERS + "</script>")
    long count(long userId, String symbol, String side, LocalDate from, LocalDate to);

    @Select("<script>SELECT " + ROW_FIELDS + IMPORT_FIELDS
            + FILTERS + " ORDER BY trade_date DESC, source_ref LIMIT #{size} OFFSET #{offset}</script>")
    List<ImportedTrade> page(long userId, String symbol, String side, LocalDate from, LocalDate to,
                             int size, long offset);

    @Insert("""
            INSERT INTO hsbc_trade (user_id, source_ref, symbol, side, trade_date, settlement_date,
                                    price, quantity, settlement_amount, imported_at, import_source)
            VALUES (#{userId}, #{row.sourceRef}, #{row.symbol}, #{row.side}, #{row.tradeDate},
                    #{row.settlementDate}, #{row.price}, #{row.quantity}, #{row.settlementAmount}, UTC_TIMESTAMP(3), #{importSource})
            """)
    void insert(long userId, Row row, String importSource);

    @Select("SELECT " + ROW_FIELDS + " FROM hsbc_trade WHERE user_id = #{userId} AND source_ref = #{ref} FOR UPDATE")
    Row findForUpdate(long userId, String ref);

    @Select("<script>SELECT " + ROW_FIELDS + " FROM hsbc_trade WHERE user_id = #{userId} AND source_ref IN "
            + "<foreach collection='refs' item='ref' open='(' separator=',' close=')'>#{ref}</foreach></script>")
    List<Row> findByRefs(long userId, List<String> refs);

    @Select("SELECT " + ROW_FIELDS + IMPORT_FIELDS + "FROM hsbc_trade WHERE user_id = #{userId} ORDER BY trade_date DESC, source_ref")
    List<ImportedTrade> list(long userId);
}
