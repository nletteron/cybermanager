package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.customer.CustomerDebtReportView;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.customer.GeneratedArchiveFile;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.customer.GeneratedArchiveFileRepository;
import com.cybermanager.domain.queries.customer.ExportCustomerDebtReportQuery;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@Transactional
public class ExportCustomerDebtReportUseCase {

    private static final DateTimeFormatter CSV_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final String DEBT_REPORT_MEDIA_TYPE_PDF = "application/pdf";

    private final CustomerRepository customerRepository;
    private final DebtRepository debtRepository;
    private final GeneratedArchiveFileRepository generatedArchiveFileRepository;

    public ExportCustomerDebtReportUseCase(
            CustomerRepository customerRepository,
            DebtRepository debtRepository,
            GeneratedArchiveFileRepository generatedArchiveFileRepository
    ) {
        this.customerRepository = customerRepository;
        this.debtRepository = debtRepository;
        this.generatedArchiveFileRepository = generatedArchiveFileRepository;
    }

    @Transactional(readOnly = true)
    public CustomerDebtReportView execute(ExportCustomerDebtReportQuery query) {
        var reportEntries = debtReportEntries();
        var result = new CustomerDebtReportView(
                "customer-open-debts-report.pdf",
                DEBT_REPORT_MEDIA_TYPE_PDF,
                buildDebtReportPdf(reportEntries)
        );
        generatedArchiveFileRepository.save(GeneratedArchiveFile.create(result.fileName(), "PDF_DEBTS", query.actorEmail(), LocalDateTime.now()));
        return result;
    }

    private List<DebtReportEntry> debtReportEntries() {
        Map<CustomerId, List<DebtRecord>> openDebtsByCustomer = debtRepository.findOpenDebts().stream()
                .collect(Collectors.groupingBy(DebtRecord::customerId));
        List<DebtReportEntry> result;

        if (openDebtsByCustomer.isEmpty()) {
            result = List.of();
        } else {
            result = openDebtsByCustomer.entrySet().stream()
                    .map(this::toDebtReportEntry)
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(entry -> entry.customer().name()))
                    .toList();
        }

        return result;
    }

    private DebtReportEntry toDebtReportEntry(Map.Entry<CustomerId, List<DebtRecord>> entry) {
        return customerRepository.findById(entry.getKey())
                .map(customer -> new DebtReportEntry(
                        customer,
                        entry.getValue().stream().sorted(Comparator.comparing(DebtRecord::createdAt)).toList(),
                        entry.getValue().stream().map(debt -> debt.amount().amount()).reduce(BigDecimal.ZERO, BigDecimal::add)
                ))
                .orElse(null);
    }

    private byte[] buildDebtReportPdf(List<DebtReportEntry> entries) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font boldFont = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDPage page = new PDPage(PDRectangle.A4);
            document.addPage(page);
            PDPageContentStream stream = new PDPageContentStream(document, page);
            float y = 800;
            stream.beginText();
            stream.setFont(boldFont, 14);
            stream.newLineAtOffset(50, y);
            stream.showText("Rapport complet des dettes ouvertes");
            stream.endText();
            y -= 28;

            for (DebtReportEntry entry : entries) {
                if (y < 120) {
                    stream.close();
                    page = new PDPage(PDRectangle.A4);
                    document.addPage(page);
                    stream = new PDPageContentStream(document, page);
                    y = 800;
                }
                stream.beginText();
                stream.setFont(boldFont, 11);
                stream.newLineAtOffset(50, y);
                stream.showText(entry.customer().name() + " - " + entry.customer().type().name() + " - Total " + entry.total().toPlainString() + " EUR");
                stream.endText();
                y -= 18;
                for (DebtRecord debt : entry.debts()) {
                    if (y < 80) {
                        stream.close();
                        page = new PDPage(PDRectangle.A4);
                        document.addPage(page);
                        stream = new PDPageContentStream(document, page);
                        y = 800;
                    }
                    stream.beginText();
                    stream.setFont(font, 9);
                    stream.newLineAtOffset(60, y);
                    stream.showText(csvValue(debt.createdAt()) + " | " + debt.label() + " | " + debt.amount().amount().toPlainString() + " EUR");
                    stream.endText();
                    y -= 14;
                }
                y -= 10;
            }
            stream.close();
            document.save(output);
            return output.toByteArray();
        } catch (Exception exception) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.DEBT_REPORT_EXPORT_FAILED, "Debt report export failed");
        }
    }

    private String csvValue(Object value) {
        String result;

        if (value == null) {
            result = "";
        } else if (value instanceof LocalDateTime localDateTime) {
            result = localDateTime.format(CSV_DATE_TIME);
        } else {
            result = String.valueOf(value);
        }

        return result;
    }

}
