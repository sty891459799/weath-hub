package com.wealthhub.wealthserver.trade.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record PortfolioHistory(LocalDate start, List<Point> points, List<Trade> trades) {
    public record Point(LocalDate date, BigDecimal marketValue, BigDecimal tradingPnl, BigDecimal unrealizedPnl) {}
    public record Trade(LocalDate date, String symbol, String side, int quantity, String price) {}
}
