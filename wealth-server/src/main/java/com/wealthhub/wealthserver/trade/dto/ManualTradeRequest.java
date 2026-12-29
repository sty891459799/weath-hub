package com.wealthhub.wealthserver.trade.dto;

import java.time.LocalDate;
import java.util.UUID;

public record ManualTradeRequest(UUID requestId, String symbol, String side, LocalDate tradeDate,
                                 int quantity, String price) {}
