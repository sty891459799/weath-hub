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

    public StatementPreview preview(byte[] pdf) throws IOException {
        var rows = new ArrayList<StatementPreview.Row>();
        int skipped = 0;
        try (var document = Loader.loadPDF(pdf)) {
            var stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            String symbol = null;
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                var sections = SECTION.split(stripper.getText(document), 2);
                if (sections.length != 2) {
                    symbol = null;
                    continue;
                }

                String section = sections[1];
                var references = REFERENCE.matcher(section);
                int cursor = 0;
                while (references.find()) {
                    String block = section.substring(cursor, references.start());
                    cursor = references.end();
                    var securities = SECURITY.matcher(block);
                    while (securities.find()) {
                        symbol = "SHS".equals(securities.group(2)) ? securities.group(1) : null;
                    }
                    var row = parseTrade(block, symbol, references.group(1), references.group(2));
                    if (row == null) skipped++;
                    else rows.add(row);
                }
            }
        }
        return new StatementPreview(rows, skipped);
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
