package com.wealthhub.wealthserver.trade.dto;

import java.time.LocalDate;

public record ImportedTrade(String symbol, String side, LocalDate tradeDate, LocalDate settlementDate,
                            String price, int quantity, String settlementAmount, String sourceRef,
                            String importedAt, String importSource) {}
