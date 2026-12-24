package com.wealthhub.wealthserver.trade.dto;

import java.time.LocalDate;
import java.util.List;

public record StatementPreview(List<Row> rows, int skipped, Status status,
                               int dividends, int fees, int otherNonTrades, int unsupported) {
    public enum Status { NO_TRADES, UNRECOGNIZED, PARTIAL, SUCCESS }

    public record Row(String symbol, String side, LocalDate tradeDate, LocalDate settlementDate,
                      String price, int quantity, String settlementAmount, String sourceRef) {}
}
