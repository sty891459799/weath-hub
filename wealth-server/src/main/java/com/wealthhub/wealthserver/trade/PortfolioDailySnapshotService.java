package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.market.service.ClosingQuoteMapper;
import com.wealthhub.wealthserver.market.service.PortfolioMarketHistory;
import com.wealthhub.wealthserver.trade.PortfolioDailySnapshotMapper.Snapshot;
import com.wealthhub.wealthserver.trade.dto.ImportedTrade;
import com.wealthhub.wealthserver.trade.dto.PortfolioHistory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

@Service
public class PortfolioDailySnapshotService {
    private static final String CALENDAR = "SPY";
    private static final System.Logger LOG = System.getLogger(PortfolioDailySnapshotService.class.getName());
    private static final Comparator<ImportedTrade> TRADE_ORDER =
            Comparator.comparing(ImportedTrade::tradeDate).thenComparing(ImportedTrade::sourceRef);

    private final HsbcTradeService users;
    private final HsbcTradeMapper trades;
    private final PortfolioDailySnapshotMapper snapshots;
    private final ClosingQuoteMapper quotes;
    private final PortfolioMarketHistory market;
    private final TransactionTemplate transaction;

    public PortfolioDailySnapshotService(HsbcTradeService users, HsbcTradeMapper trades,
            PortfolioDailySnapshotMapper snapshots, ClosingQuoteMapper quotes,
            PortfolioMarketHistory market, TransactionTemplate transaction) {
        this.users = users;
        this.trades = trades;
        this.snapshots = snapshots;
        this.quotes = quotes;
        this.market = market;
        this.transaction = transaction;
    }

    public PortfolioHistory history(String username) {
        long userId = users.userId(username);
        var ledger = trades.list(userId);
        var start = firstBuy(ledger);
        if (start == null) return new PortfolioHistory(null, List.of(), List.of());
        String version = ledgerVersion(ledger);
        var points = snapshots.list(userId).stream()
                .filter(row -> !row.snapshotDate().isBefore(start) && version.equals(row.ledgerVersion()))
                .map(row -> new PortfolioHistory.Point(row.snapshotDate(), row.marketValue(),
                        row.realizedPnl() == null || row.unrealizedPnl() == null
                                ? null : row.realizedPnl().add(row.unrealizedPnl()), row.unrealizedPnl()))
                .toList();
        var markers = ledger.stream().filter(row -> !row.tradeDate().isBefore(start)).sorted(TRADE_ORDER)
                .map(row -> new PortfolioHistory.Trade(row.tradeDate(), row.symbol(), row.side(), row.quantity(), row.price()))
                .toList();
        return new PortfolioHistory(start, points, markers);
    }

    @Async
    @TransactionalEventListener
    public synchronized void afterManualDelete(HsbcTradeService.ManualTradeDeleted event) {
        var end = quotes.publishedDate();
        if (end != null) refreshUser(event.userId(), end, false);
    }

    public synchronized void reconcile() {
        var end = quotes.publishedDate();
        if (end == null) return;
        for (long id : snapshots.userIds()) {
            if (Thread.currentThread().isInterrupted()) return;
            try {
                refreshUser(id, end, true);
            } catch (RuntimeException failure) {
                LOG.log(System.Logger.Level.WARNING, "Portfolio snapshot refresh failed for user " + id, failure);
            }
        }
    }

    private void refreshUser(long id, LocalDate end, boolean allowBackfill) {
        var ledger = trades.list(id);
        var start = firstBuy(ledger);
        if (start == null) {
            snapshots.clear(id);
            return;
        }
        if (start.isAfter(end)) return;
        var previous = snapshots.list(id);
        String version = ledgerVersion(ledger);
        var priceMissing = previous.stream().filter(row -> row.marketValue() == null)
                .map(Snapshot::snapshotDate).min(LocalDate::compareTo).orElse(null);
        boolean rebuilt = previous.isEmpty() || previous.stream().anyMatch(row -> !version.equals(row.ledgerVersion()));
        var from = rebuilt ? start : previous.getLast().snapshotDate().plusDays(1);
        if (!rebuilt && priceMissing != null && priceMissing.isBefore(from)) from = priceMissing;
        if (from.isAfter(end)) return;

        var calendar = prices(CALENDAR, start, end);
        if (!calendar.containsKey(end) || (rebuilt && (calendar.isEmpty() || calendar.firstKey().isAfter(start.plusDays(4))))) {
            if (!allowBackfill) return;
            market.backfill(CALENDAR, rebuilt ? start : from, end);
            calendar = prices(CALENDAR, start, end);
            if (!calendar.containsKey(end) || calendar.firstKey().isAfter(start.plusDays(4))) return;
        }
        var dates = new TreeSet<>(calendar.keySet());
        var byDate = new TreeMap<LocalDate, List<ImportedTrade>>();
        var firstBySymbol = new TreeMap<String, LocalDate>();
        for (var row : ledger.stream().sorted(TRADE_ORDER).toList()) {
            if (row.tradeDate().isBefore(start) || row.tradeDate().isAfter(end)) continue;
            byDate.computeIfAbsent(row.tradeDate(), ignored -> new ArrayList<>()).add(row);
            firstBySymbol.putIfAbsent(row.symbol(), row.tradeDate());
            dates.add(row.tradeDate());
        }
        dates.add(end);

        var prices = new HashMap<String, Map<LocalDate, BigDecimal>>();
        var splits = new HashMap<String, Map<LocalDate, BigDecimal>>();
        for (var entry : firstBySymbol.entrySet()) {
            var symbol = entry.getKey();
            var first = entry.getValue();
            var values = prices(symbol, first, end);
            var missing = dates.tailSet(first.isAfter(from) ? first : from, true).stream().filter(date -> !values.containsKey(date)).toList();
            if (allowBackfill && !missing.isEmpty()) {
                market.backfill(symbol, missing.getFirst(), missing.getLast());
                prices.put(symbol, prices(symbol, first, end));
            } else prices.put(symbol, values);
            splits.put(symbol, allowBackfill ? market.splits(symbol, first.plusDays(1), end)
                    : market.cachedSplits(symbol, first.plusDays(1), end));
        }

        var positions = new HashMap<String, Position>();
        var updates = new ArrayList<Snapshot>();
        for (var day : dates) {
            for (var entry : positions.entrySet()) {
                var ratios = splits.get(entry.getKey());
                if (ratios != null && ratios.containsKey(day)) entry.getValue().applySplit(ratios.get(day));
            }
            var dailySides = new HashMap<String, String>();
            for (var row : byDate.getOrDefault(day, List.of())) {
                var position = positions.computeIfAbsent(row.symbol(), ignored -> new Position());
                var side = dailySides.putIfAbsent(row.symbol(), row.side());
                if (side != null && !side.equals(row.side())) position.costKnown = false;
                position.apply(row);
            }
            for (var position : positions.values()) {
                if (position.quantity.signum() < 0) position.quantityKnown = false;
            }
            if (!day.isBefore(from)) updates.add(point(day, positions, prices, splits, firstBySymbol, version));
        }

        long valued = updates.stream().filter(row -> row.marketValue() != null).count();
        if (valued < updates.size()) {
            var missingSplits = firstBySymbol.keySet().stream()
                    .filter(symbol -> splits.get(symbol) == null).limit(12).toList();
            var missingPrices = positions.entrySet().stream()
                    .filter(entry -> entry.getValue().quantity.signum() > 0 && !prices.get(entry.getKey()).containsKey(end))
                    .map(Map.Entry::getKey).sorted().limit(12).toList();
            LOG.log(System.Logger.Level.INFO,
                    "Portfolio history {0}: valued {1} of {2} days through {3}; unverified splits={4}; missing latest closes={5}",
                    id, valued, updates.size(), end, missingSplits, missingPrices);
        }

        transaction.executeWithoutResult(status -> {
            // A concurrent import invalidates the values calculated from the earlier ledger.
            if (!version.equals(ledgerVersion(trades.list(id)))) return;
            snapshots.deleteBefore(id, start);
            for (int i = 0; i < updates.size(); i += 250) {
                snapshots.save(id, updates.subList(i, Math.min(i + 250, updates.size())));
            }
        });
    }

    private static Snapshot point(LocalDate day, Map<String, Position> positions,
            Map<String, Map<LocalDate, BigDecimal>> prices, Map<String, Map<LocalDate, BigDecimal>> splits,
            Map<String, LocalDate> firstBySymbol, String version) {
        BigDecimal market = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;
        BigDecimal unrealized = BigDecimal.ZERO;
        boolean marketKnown = true;
        boolean realizedKnown = true;
        boolean unrealizedKnown = true;
        for (var entry : positions.entrySet()) {
            var symbol = entry.getKey();
            var position = entry.getValue();
            boolean splitKnown = splits.get(symbol) != null || day.equals(firstBySymbol.get(symbol));
            var close = prices.get(symbol).get(day);
            var value = position.quantity.signum() == 0 ? BigDecimal.ZERO
                    : close == null ? null : close.multiply(position.quantity);
            marketKnown &= splitKnown && position.quantityKnown && value != null;
            realizedKnown &= splitKnown && position.costKnown;
            unrealizedKnown &= splitKnown && position.costKnown && value != null;
            if (value != null) {
                market = market.add(value);
                unrealized = unrealized.add(value.subtract(position.cost));
            }
            realized = realized.add(position.realized);
        }
        return new Snapshot(day, marketKnown ? scale(market) : null, realizedKnown ? scale(realized) : null,
                unrealizedKnown ? scale(unrealized) : null, version);
    }

    private TreeMap<LocalDate, BigDecimal> prices(String symbol, LocalDate first, LocalDate end) {
        var values = new TreeMap<LocalDate, BigDecimal>();
        quotes.history(symbol, first, end).forEach(row -> values.put(row.date(), row.closePrice()));
        return values;
    }

    private static LocalDate firstBuy(List<ImportedTrade> rows) {
        return rows.stream().filter(row -> "BUY".equals(row.side())).map(ImportedTrade::tradeDate)
                .min(LocalDate::compareTo).orElse(null);
    }

    private static String ledgerVersion(List<ImportedTrade> rows) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            rows.stream().sorted(TRADE_ORDER).map(Objects::toString).forEach(row -> {
                digest.update(row.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            });
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(12, RoundingMode.HALF_EVEN);
    }

    private static final class Position {
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal cost = BigDecimal.ZERO;
        BigDecimal realized = BigDecimal.ZERO;
        boolean quantityKnown = true;
        boolean costKnown = true;

        void applySplit(BigDecimal ratio) {
            quantity = scale(quantity.multiply(ratio));
        }

        void apply(ImportedTrade row) {
            var shares = BigDecimal.valueOf(row.quantity());
            var amount = new BigDecimal(row.settlementAmount()).abs();
            if ("BUY".equals(row.side())) {
                quantity = quantity.add(shares);
                cost = cost.add(amount);
                return;
            }
            if (quantity.compareTo(shares) < 0) costKnown = false;
            if (costKnown) {
                var released = quantity.compareTo(shares) == 0 ? cost
                        : cost.multiply(shares).divide(quantity, 12, RoundingMode.HALF_EVEN);
                cost = cost.subtract(released);
                realized = realized.add(amount.subtract(released));
            }
            quantity = quantity.subtract(shares);
        }
    }
}
