package com.wealthhub.wealthserver.trade.dto;

import java.util.List;

public record ImportedTradePage(List<ImportedTrade> items, long total, int page, int size) {}
