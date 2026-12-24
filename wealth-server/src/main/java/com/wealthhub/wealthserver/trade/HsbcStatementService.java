package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.StatementPreview;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class HsbcStatementService {
    private static final Pattern SECTION = Pattern.compile("(?i)Transaction\\s+summary");
    private static final Pattern REFERENCE = Pattern.compile("(?i)Reference:\\s*([A-Z0-9-]+)\\s+Type:\\s*([A-Z]+)");
    private static final Pattern SECURITY = Pattern.compile("(?m)^\\h*([A-Z][A-Z0-9.]{0,15})\\h+[^\\r\\n]*?\\((SHS|UNT)\\)");
    private static final String DATE = "(\\d{1,2}[A-Z]{3}(?:\\d{4}|\\d{2}))";
    private static final Pattern TRADE = Pattern.compile(DATE + "\\s+" + DATE
            + "\\s+USD\\s+([0-9,.]+)\\s+(-?[0-9,]+-?)\\s+USD\\s+(-?[0-9,.]+)\\s*$");
    private static final DateTimeFormatter FULL_DATE = dateFormat(false);
    private static final DateTimeFormatter SHORT_DATE = dateFormat(true);

    private static final Pattern CHARGES = Pattern.compile("(?i)Charges\\s+and\\s+income\\s+summary");
    private static final Pattern ENTRY = Pattern.compile("(?m)^\\h*" + DATE + "\\h+");
    private static final Pattern DATE_PAIR = Pattern.compile(DATE + "\\s+" + DATE);
    private static final Pattern FOREIGN_CURRENCY = Pattern.compile(DATE + "\\s+" + DATE + "\\s+(?!USD\\b)[A-Z]{3}\\b");
    private static final Pattern BANK = Pattern.compile("(?i)\\bHSBC\\b|Hongkong and Shanghai Banking Corporation|\\bINVSTM0011\\b");
    private static final Pattern PORTFOLIO = Pattern.compile("(?i)Portfolio\\s+(?:summary|details)");
    private static final Pattern PERIOD = Pattern.compile("(?i)Period\\s*:\\s*From\\b");

    public StatementPreview preview(byte[] pdf) throws IOException {
        var rows = new ArrayList<StatementPreview.Row>();
        int skipped = 0, dividends = 0, fees = 0, other = 0, unsupported = 0;
        boolean bank = false, period = false, portfolio = false, activity = false;
        try (var document = Loader.loadPDF(pdf)) {
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String symbol = null;
            boolean fund = false;
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document);
                bank |= BANK.matcher(text).find();
                period |= PERIOD.matcher(text).find();
                portfolio |= PORTFOLIO.matcher(text).find();

                var charges = CHARGES.split(text, 2);
                if (charges.length == 2) {
                    activity = true;
                    var entries = ENTRY.matcher(charges[1]);
                    var starts = new ArrayList<Integer>();
                    while (entries.find()) starts.add(entries.start());
                    starts.add(charges[1].length());
                    for (int i = 0; i + 1 < starts.size(); i++) {
                        String entry = charges[1].substring(starts.get(i), starts.get(i + 1)).toUpperCase(Locale.ROOT);
                        if (entry.contains("DIVIDEND")) dividends++;
                        else if (Pattern.compile("\\b(?:FEE|CHARGE|COMMISSION|TAX)\\b").matcher(entry).find()) fees++;
                        else other++;
                    }
                }
                var sections = SECTION.split(charges[0], 2);
                if (sections.length != 2) {
                    symbol = null;
                    fund = false;
                    continue;
                }

                activity = true;
                String section = sections[1];
                var references = REFERENCE.matcher(section);
                int cursor = 0;
                while (references.find()) {
                    String block = section.substring(cursor, references.start());
                    cursor = references.end();
                    var dates = DATE_PAIR.matcher(block);
                    int candidates = 0;
                    while (dates.find()) candidates++;
                    skipped += Math.max(0, candidates - 1);

                    var securities = SECURITY.matcher(block);
                    while (securities.find()) {
                        symbol = securities.group(1);
                        fund = "UNT".equals(securities.group(2));
                    }
                    String type = references.group(2).toUpperCase(Locale.ROOT);
                    if ("PUR".equals(type) || "SAL".equals(type)) {
                        if (fund || FOREIGN_CURRENCY.matcher(block).find()) unsupported++;
                        else {
                            var row = parseTrade(block, symbol, references.group(1), type);
                            if (row == null) skipped++;
                            else rows.add(row);
                        }
                    } else {
                        other++;
                    }
                }
                var remaining = DATE_PAIR.matcher(section.substring(cursor));
                while (remaining.find()) skipped++;
            }
        }
        if (!(bank && period && (portfolio || activity))) {
            return new StatementPreview(java.util.List.of(), 0, StatementPreview.Status.UNRECOGNIZED, 0, 0, 0, 0);
        }
        var status = skipped > 0 ? StatementPreview.Status.PARTIAL
                : rows.isEmpty() ? StatementPreview.Status.NO_TRADES : StatementPreview.Status.SUCCESS;
        return new StatementPreview(rows, skipped, status, dividends, fees, other, unsupported);
    }

    private StatementPreview.Row parseTrade(String block, String symbol, String reference, String type) {
        var match = TRADE.matcher(block);
        if (symbol == null || !match.find()) return null;
        String side = switch (type.toUpperCase(Locale.ROOT)) {
            case "PUR" -> "BUY";
            case "SAL" -> "SELL";
            default -> null;
        };
        String shares = match.group(4).replace(",", "");
        if (side == null || ("BUY".equals(side) && shares.contains("-"))) return null;
        try {
            int quantity = Math.abs(Integer.parseInt(shares.replaceFirst("-$", "")));
            if (quantity <= 0) return null;
            String price = match.group(3).replace(",", "");
            String amount = match.group(5).replace(",", "");
            if (new java.math.BigDecimal(price).signum() <= 0) return null;
            new java.math.BigDecimal(amount);
            return new StatementPreview.Row(symbol, side, parseDate(match.group(1)), parseDate(match.group(2)),
                    price, quantity, amount, "HSBC:" + reference);
        } catch (DateTimeParseException | NumberFormatException exception) {
            return null;
        }
    }

    private static LocalDate parseDate(String value) {
        return LocalDate.parse(value, value.length() <= 7 ? SHORT_DATE : FULL_DATE);
    }

    private static DateTimeFormatter dateFormat(boolean shortYear) {
        var builder = new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dMMM");
        if (shortYear) builder.appendValueReduced(ChronoField.YEAR, 2, 2, 2000);
        else builder.appendPattern("uuuu");
        return builder.toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT);
    }
}
