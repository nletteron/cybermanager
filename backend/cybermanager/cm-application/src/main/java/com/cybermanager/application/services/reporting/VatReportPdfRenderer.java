package com.cybermanager.application.services.reporting;

import com.cybermanager.application.services.shared.DateTimeLabelFormatter;
import com.cybermanager.application.views.reporting.VatReportRow;
import com.cybermanager.application.views.reporting.VatReportView;
import com.cybermanager.domain.queries.reporting.VatReportQuery;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class VatReportPdfRenderer {

    private static final PDRectangle PAGE_SIZE = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
    private static final float MARGIN = 34;
    private static final float FONT_SIZE = 9;
    private static final float LINE_HEIGHT = 12;
    private static final float[] WIDTHS = {103, 192, 126, 128, 98, 126};
    private static final List<String> HEADINGS = List.of("Date d'achat", "Produit / offre", "Type / catégorie", "Client", "Montant (EUR)", "TVA (EUR)");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public byte[] render(VatReportQuery query, VatReportView report) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream();
             var fontData = PDFont.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf")) {
            PDFont font = PDType0Font.load(document, fontData);
            int rowIndex = 0;
            do {
                var page = new PDPage(PAGE_SIZE);
                document.addPage(page);
                try (var content = new PDPageContentStream(document, page)) {
                    float y = writeHeader(content, font, query, report);
                    while (rowIndex < report.rows().size()) {
                        var cells = cells(font, rowValues(report.rows().get(rowIndex)));
                        float height = cells.stream().mapToInt(List::size).max().orElse(1) * LINE_HEIGHT + 8;
                        if (y - height < MARGIN + 15) {
                            break;
                        }
                        writeRow(content, font, cells, y, height, rowIndex % 2 == 0);
                        y -= height;
                        rowIndex++;
                    }
                    if (report.rows().isEmpty()) {
                        write(content, font, FONT_SIZE, MARGIN + 5, y - 14, "Aucun achat pour les filtres sélectionnés.");
                    }
                    write(content, font, FONT_SIZE, MARGIN, MARGIN - 10, "Page " + document.getNumberOfPages());
                }
            } while (rowIndex < report.rows().size());

            document.save(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Impossible de générer le rapport de TVA.", exception);
        }
    }

    private float writeHeader(PDPageContentStream content, PDFont font, VatReportQuery query, VatReportView report) throws IOException {
        float top = PAGE_SIZE.getHeight() - MARGIN;
        write(content, font, 20, MARGIN, top, "Rapport de TVA");
        write(content, font, 11, MARGIN, top - 22, period(query));
        write(content, font, 11, MARGIN, top - 39,
                "%d ligne(s)   |   Achats : %s EUR   |   TVA : %s EUR   |   Sans TVA renseignée : %d".formatted(
                        report.rows().size(), money(report.purchaseTotal()), money(report.vatTotal()), report.missingVatCount()));

        var filters = new ArrayList<String>();
        if (query.type() != null) {
            filters.add(typeLabel(query.type().name()));
        }
        addFilter(filters, "Produit / offre", query.item());
        addFilter(filters, "Catégorie", query.category());
        addFilter(filters, "Client", query.customer());
        float y = top - 51;
        if (!filters.isEmpty()) {
            var filterLines = wrap(font, String.join("  |  ", filters), PAGE_SIZE.getWidth() - MARGIN * 2);
            if (filterLines.size() > 5) {
                filterLines.subList(4, filterLines.size()).clear();
                filterLines.add("…");
            }
            for (String line : filterLines) {
                write(content, font, FONT_SIZE, MARGIN, y - 12, line);
                y -= LINE_HEIGHT;
            }
        }
        float tableTop = y - 9;
        writeRow(content, font, cells(font, HEADINGS), tableTop, 22, true);
        return tableTop - 22;
    }

    private void addFilter(List<String> filters, String label, String value) {
        if (!value.isBlank()) {
            filters.add(label + " : " + value);
        }
    }

    private String period(VatReportQuery query) {
        String label = "Toutes les dates";
        if (query.startDate() != null && query.endDate() != null) {
            label = "Du " + query.startDate().format(DATE) + " au " + query.endDate().format(DATE);
        } else if (query.startDate() != null) {
            label = "À partir du " + query.startDate().format(DATE);
        } else if (query.endDate() != null) {
            label = "Jusqu'au " + query.endDate().format(DATE);
        }
        return label;
    }

    private List<String> rowValues(VatReportRow row) {
        var purchase = row.purchase();
        String category = typeLabel(purchase.purchaseType());
        if (purchase.category() != null) {
            category += "\n" + purchase.category();
        }
        String vat = purchase.vatAmount() == null ? "Non renseignée" : money(purchase.vatAmount());
        if (purchase.reconstructed()) {
            vat += "\nTaux actuel";
        }
        return List.of(
                DateTimeLabelFormatter.format(purchase.purchasedAt()), textOrDash(purchase.label()) + " × " + purchase.quantity(),
                category, textOrDash(row.customerName()), money(purchase.purchaseAmount()), vat
        );
    }

    private List<List<String>> cells(PDFont font, List<String> values) throws IOException {
        var result = new ArrayList<List<String>>();
        for (int index = 0; index < values.size(); index++) {
            result.add(wrap(font, values.get(index), WIDTHS[index] - 10));
        }
        return result;
    }

    private void writeRow(PDPageContentStream content, PDFont font, List<List<String>> cells,
                          float top, float height, boolean shaded) throws IOException {
        if (shaded) {
            content.setNonStrokingColor(0.94f, 0.96f, 0.98f);
            content.addRect(MARGIN, top - height, PAGE_SIZE.getWidth() - MARGIN * 2, height);
            content.fill();
        }
        float x = MARGIN;
        for (int index = 0; index < cells.size(); index++) {
            float y = top - 12;
            for (String line : cells.get(index)) {
                write(content, font, FONT_SIZE, x + 5, y, line);
                y -= LINE_HEIGHT;
            }
            x += WIDTHS[index];
        }
    }

    private List<String> wrap(PDFont font, String text, float width) throws IOException {
        var lines = new ArrayList<String>();
        for (String paragraph : text.split("\\R", -1)) {
            StringBuilder current = new StringBuilder();
            float lineWidth = 0;
            for (int codePoint : paragraph.codePoints().toArray()) {
                String character = printable(font, codePoint);
                float characterWidth = font.getStringWidth(character) * FONT_SIZE / 1000;
                if (lineWidth + characterWidth > width && !current.isEmpty()) {
                    lines.add(current.toString());
                    current.setLength(0);
                    lineWidth = 0;
                }
                current.append(character);
                lineWidth += characterWidth;
            }
            lines.add(current.toString());
        }
        return lines;
    }

    private String printable(PDFont font, int codePoint) throws IOException {
        String character = Character.isISOControl(codePoint) ? " " : Character.toString(codePoint);
        try {
            font.encode(character);
        } catch (IllegalArgumentException unsupported) {
            character = "?";
        }
        return character;
    }

    private void write(PDPageContentStream content, PDFont font, float size, float x, float y, String text) throws IOException {
        content.setNonStrokingColor(0.12f, 0.17f, 0.24f);
        content.beginText();
        content.setFont(font, size);
        content.newLineAtOffset(x, y);
        content.showText(text);
        content.endText();
    }

    private String money(BigDecimal amount) {
        return amount == null ? "-" : String.format(Locale.FRANCE, "%.2f", amount);
    }

    private String textOrDash(String text) {
        return text == null || text.isBlank() ? "-" : text;
    }

    private String typeLabel(String type) {
        return switch (type) {
            case "PRODUCTS" -> "Produit";
            case "SUBSCRIPTION" -> "Abonnement";
            case "CONNECTION_TIME" -> "Temps de connexion";
            case null, default -> "-";
        };
    }

}
