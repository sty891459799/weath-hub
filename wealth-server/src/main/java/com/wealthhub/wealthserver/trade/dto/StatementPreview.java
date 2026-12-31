package com.wealthhub.wealthserver.trade.dto;

import java.time.LocalDate;
import java.util.List;

public record StatementPreview(List<Row> rows, int skipped, Status status,
                               int dividends, int fees, int otherNonTrades, int unsupported,
                               List<String> duplicateRefs, List<String> conflictRefs) {
    public StatementPreview(List<Row> rows, int skipped, Status status,
                            int dividends, int fees, int otherNonTrades, int unsupported) {
        this(rows, skipped, status, dividends, fees, otherNonTrades, unsupported, List.of(), List.of());
    }

    public enum Status { NO_TRADES, UNRECOGNIZED, PARTIAL, SUCCESS }

    public record Row(String symbol, String side, LocalDate tradeDate, LocalDate settlementDate,
                      String price, int quantity, String settlementAmount, String sourceRef) {}
}
