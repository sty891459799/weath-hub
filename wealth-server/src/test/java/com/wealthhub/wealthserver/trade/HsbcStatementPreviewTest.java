package com.wealthhub.wealthserver.trade;

import com.wealthhub.wealthserver.trade.dto.StatementPreview.Status;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HsbcStatementPreviewTest {
    private static final String HEADER = """
            HSBC Investment Statement
            Period : From 20JAN2026 to 16FEB2026
            Portfolio details
            """;
    private static final String BUY = """
            Transaction summary
            MSFT MICROSOFT (USD) (SHS)
            21JAN2026 22JAN2026 USD 450.00 1 USD 450.00
            Reference: PUR001 Type: PUR
            """;
    private final HsbcStatementService service = new HsbcStatementService();

    @Test
    void distinguishesNoTradesFromIncomeAndFees() throws IOException {
        var result = service.preview(pdf(HEADER + """
                Charges and income summary
                28JAN2026 CASH DIVIDEND USD 3.00
                30JAN2026 MONTHLY PLATFORM FEE HKD 28.00
                01FEB2026 INTEREST USD 1.00
                """));
        assertEquals(Status.NO_TRADES, result.status());
        assertEquals(1, result.dividends());
        assertEquals(1, result.fees());
        assertEquals(1, result.otherNonTrades());
    }

    @Test
    void rejectsUnrecognizablePdf() throws IOException {
        var result = service.preview(pdf("Unrelated document"));
        assertEquals(Status.UNRECOGNIZED, result.status());
        assertEquals(0, result.rows().size());
    }

    @Test
    void countsMalformedTradeIncludingMissingReference() throws IOException {
        var result = service.preview(pdf(HEADER + BUY + """
                22JAN2026 23JAN2026 USD 450.00 ? USD 450.00
                Reference: PUR002 Type: PUR
                23JAN2026 26JAN2026 USD 450.00 1 USD 450.00
                """));
        assertEquals(Status.PARTIAL, result.status());
        assertEquals(1, result.rows().size());
        assertEquals(2, result.skipped());
    }

    @Test
    void parsesValidTradeAndSeparatesFund() throws IOException {
        var result = service.preview(pdf(HEADER + BUY + """
                U50013 HSBC FUND (HKD) (UNT)
                27JAN2026 28JAN2026 HKD 12.01150 8.325000 HKD 100.00
                Reference: PUR003 Type: PUR
                """));
        assertEquals(Status.SUCCESS, result.status());
        assertEquals("MSFT", result.rows().getFirst().symbol());
        assertEquals(1, result.unsupported());
        assertEquals(0, result.skipped());
    }

    private byte[] pdf(String text) throws IOException {
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            var page = new PDPage();
            document.addPage(page);
            try (var stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
                stream.setLeading(15);
                stream.newLineAtOffset(36, 740);
                for (String line : text.lines().toList()) {
                    stream.showText(line);
                    stream.newLine();
                }
                stream.endText();
            }
            document.save(output);
            return output.toByteArray();
        }
    }
}
