package com.cybermanager.application.usecases.customer;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.customer.CustomerArchiveResultView;
import com.cybermanager.domain.businessobjects.customer.Customer;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.customer.GeneratedArchiveFile;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.commands.customer.ArchiveCustomersCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.customer.CustomerRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.customer.GeneratedArchiveFileRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.CustomerType;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
public class ArchiveCustomersUseCase {

    private static final DateTimeFormatter CSV_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String ARCHIVE_MEDIA_TYPE_CSV = "text/csv";
    private static final String ARCHIVE_MEDIA_TYPE_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final CustomerRepository customerRepository;
    private final SaleRepository saleRepository;
    private final DebtRepository debtRepository;
    private final GeneratedArchiveFileRepository generatedArchiveFileRepository;
    private final CafeSessionRepository sessionRepository;

    public ArchiveCustomersUseCase(
            CustomerRepository customerRepository,
            SaleRepository saleRepository,
            DebtRepository debtRepository,
            GeneratedArchiveFileRepository generatedArchiveFileRepository,
            CafeSessionRepository sessionRepository
    ) {
        this.customerRepository = customerRepository;
        this.saleRepository = saleRepository;
        this.debtRepository = debtRepository;
        this.generatedArchiveFileRepository = generatedArchiveFileRepository;
        this.sessionRepository = sessionRepository;
    }

    public CustomerArchiveResultView execute(ArchiveCustomersCommand command) {
        var candidates = archiveCandidates(command.startDate(), command.endDate(), command.type());
        ArchiveDocument archiveDocument = buildArchiveDocument(command.startDate(), command.endDate(), command.type(), command.format(), candidates);
        var customerIds = candidates.stream().map(candidate -> candidate.customer().id()).toList();
        if (!customerIds.isEmpty()) {
            debtRepository.deleteByCustomerIds(customerIds);
            saleRepository.deleteByCustomerIds(customerIds);
            sessionRepository.deleteByCustomerIds(customerIds);
            customerRepository.deleteByIds(customerIds);
        }
        var result = new CustomerArchiveResultView(
                archiveDocument.fileName(),
                archiveDocument.mediaType(),
                archiveDocument.content(),
                customerIds.size()
        );
        generatedArchiveFileRepository.save(GeneratedArchiveFile.create(result.fileName(), archiveDocument.mediaType(), command.actorEmail(), LocalDateTime.now()));
        return result;
    }

    private List<ArchiveCustomerCandidate> archiveCandidates(LocalDate startDate, LocalDate endDate, String type) {
        validateArchivePeriod(startDate, endDate);
        CustomerType customerType = requestedArchiveCustomerType(type);
        List<Customer> customers = customerRepository.search("", customerType);
        List<ArchiveCustomerCandidate> result;

        if (customers.isEmpty()) {
            result = List.of();
        } else {
            var customerIds = customers.stream().map(Customer::id).toList();
            Map<CustomerId, List<Sale>> salesByCustomer = saleRepository.findByCustomerIds(customerIds).stream()
                    .collect(Collectors.groupingBy(Sale::customerId));
            Map<CustomerId, List<DebtRecord>> debtsByCustomer = debtRepository.findByCustomerIds(customerIds).stream()
                    .collect(Collectors.groupingBy(DebtRecord::customerId));
            Map<CustomerId, List<com.cybermanager.domain.businessobjects.session.CafeSession>> sessionsByCustomer = sessionRepository.findByCustomerIds(customerIds).stream()
                    .collect(Collectors.groupingBy(com.cybermanager.domain.businessobjects.session.CafeSession::customerId));

            LocalDateTime start = startDate.atStartOfDay();
            LocalDateTime endExclusive = endDate.plusDays(1).atStartOfDay();

            result = customers.stream()
                    .map(customer -> buildArchiveCandidate(customer, salesByCustomer.getOrDefault(customer.id(), List.of()), debtsByCustomer.getOrDefault(customer.id(), List.of()), sessionsByCustomer.getOrDefault(customer.id(), List.of()), start, endExclusive))
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparing(ArchiveCustomerCandidate::latestActivityAt).thenComparing(candidate -> candidate.customer().name()))
                    .toList();
        }

        return result;
    }

    private ArchiveCustomerCandidate buildArchiveCandidate(
            Customer customer,
            List<Sale> sales,
            List<DebtRecord> debts,
            List<com.cybermanager.domain.businessobjects.session.CafeSession> sessions,
            LocalDateTime start,
            LocalDateTime endExclusive
    ) {
        boolean hasUnclosedSession = sessions.stream().anyMatch(session -> session.endedAt() == null || !session.paid());
        boolean hasOpenDebt = debts.stream().anyMatch(debt -> debt.status() == DebtStatus.OPEN);
        ArchiveCustomerCandidate result = null;

        if (!hasUnclosedSession && customer.type() == CustomerType.WALK_IN && !hasOpenDebt && customer.remainingMinutes() <= 0) {
            LocalDateTime latestActivityAt = latestActivityAt(sales, debts, sessions);

            if (latestActivityAt != null && !latestActivityAt.isBefore(start) && latestActivityAt.isBefore(endExclusive)) {
                BigDecimal salesTotal = sales.stream()
                        .map(sale -> sale.totalAmount().amount())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal debtTotal = debts.stream()
                        .map(debt -> debt.amount().amount())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                result = new ArchiveCustomerCandidate(customer, latestActivityAt, sessions, sales, debts, salesTotal, debtTotal);
            }
        }

        return result;
    }

    private LocalDateTime latestActivityAt(
            List<Sale> sales,
            List<DebtRecord> debts,
            List<com.cybermanager.domain.businessobjects.session.CafeSession> sessions
    ) {
        return java.util.stream.Stream.of(
                        sales.stream().map(Sale::soldAt),
                        debts.stream().map(DebtRecord::createdAt),
                        sessions.stream().map(session -> session.endedAt() != null ? session.endedAt() : session.startedAt())
                )
                .flatMap(Function.identity())
                .filter(Objects::nonNull)
                .max(LocalDateTime::compareTo)
                .orElse(null);
    }

    private byte[] buildArchiveCsv(LocalDate startDate, LocalDate endDate, List<ArchiveCustomerCandidate> candidates) {
        StringBuilder csv = new StringBuilder();
        csv.append("customerId,name,type,status,remainingMinutes,periodStart,periodEnd,latestActivityAt,sessionCount,saleCount,debtCount,salesTotal,debtTotal,sessions,sales,debts")
                .append(System.lineSeparator());
        for (ArchiveCustomerCandidate candidate : candidates) {
            csv.append(csv(candidate.customer().id().value()))
                    .append(',')
                    .append(csv(candidate.customer().name()))
                    .append(',')
                    .append(csv(candidate.customer().type().name()))
                    .append(',')
                    .append(csv(candidate.customer().status().name()))
                    .append(',')
                    .append(candidate.customer().remainingMinutes())
                    .append(',')
                    .append(csv(startDate))
                    .append(',')
                    .append(csv(endDate))
                    .append(',')
                    .append(csv(candidate.latestActivityAt()))
                    .append(',')
                    .append(candidate.sessions().size())
                    .append(',')
                    .append(candidate.sales().size())
                    .append(',')
                    .append(candidate.debts().size())
                    .append(',')
                    .append(candidate.salesTotal())
                    .append(',')
                    .append(candidate.debtTotal())
                    .append(',')
                    .append(csv(candidate.sessions().stream()
                            .sorted(Comparator.comparing(com.cybermanager.domain.businessobjects.session.CafeSession::startedAt))
                            .map(session -> session.workstation() + " du " + csvValue(session.startedAt()) + " au " + csvValue(session.endedAt()))
                            .collect(Collectors.joining(" | "))))
                    .append(',')
                    .append(csv(candidate.sales().stream()
                            .sorted(Comparator.comparing(Sale::soldAt))
                            .map(sale -> sale.type().name() + " " + csvValue(sale.soldAt()) + " " + sale.totalAmount().amount())
                            .collect(Collectors.joining(" | "))))
                    .append(',')
                    .append(csv(candidate.debts().stream()
                            .sorted(Comparator.comparing(DebtRecord::createdAt))
                            .map(debt -> debt.status().name() + " " + csvValue(debt.createdAt()) + " " + debt.label() + " " + debt.amount().amount())
                            .collect(Collectors.joining(" | "))))
                    .append(System.lineSeparator());
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private ArchiveDocument buildArchiveDocument(LocalDate startDate, LocalDate endDate, String type, String format, List<ArchiveCustomerCandidate> candidates) {
        String normalizedFormat = format == null || format.isBlank() ? "csv" : format.toLowerCase();
        ArchiveDocument result;

        if ("xlsx".equals(normalizedFormat)) {
            result = new ArchiveDocument(
                    archiveFileName(startDate, endDate, type, "xlsx"),
                    ARCHIVE_MEDIA_TYPE_XLSX,
                    buildArchiveXlsx(startDate, endDate, candidates)
            );
        } else {
            result = new ArchiveDocument(
                    archiveFileName(startDate, endDate, type, "csv"),
                    ARCHIVE_MEDIA_TYPE_CSV,
                    buildArchiveCsv(startDate, endDate, candidates)
            );
        }

        return result;
    }

    private byte[] buildArchiveXlsx(LocalDate startDate, LocalDate endDate, List<ArchiveCustomerCandidate> candidates) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet("Archivage");
            String[] headers = {
                    "customerId", "name", "type", "status", "remainingMinutes", "periodStart", "periodEnd", "latestActivityAt",
                    "sessionCount", "saleCount", "debtCount", "salesTotal", "debtTotal", "sessions", "sales", "debts"
            };
            Row headerRow = sheet.createRow(0);
            for (int index = 0; index < headers.length; index++) {
                headerRow.createCell(index).setCellValue(headers[index]);
            }
            int rowIndex = 1;
            for (ArchiveCustomerCandidate candidate : candidates) {
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(candidate.customer().id().value().toString());
                row.createCell(1).setCellValue(candidate.customer().name());
                row.createCell(2).setCellValue(candidate.customer().type().name());
                row.createCell(3).setCellValue(candidate.customer().status().name());
                row.createCell(4).setCellValue(candidate.customer().remainingMinutes());
                row.createCell(5).setCellValue(startDate.toString());
                row.createCell(6).setCellValue(endDate.toString());
                row.createCell(7).setCellValue(csvValue(candidate.latestActivityAt()));
                row.createCell(8).setCellValue(candidate.sessions().size());
                row.createCell(9).setCellValue(candidate.sales().size());
                row.createCell(10).setCellValue(candidate.debts().size());
                row.createCell(11).setCellValue(candidate.salesTotal().doubleValue());
                row.createCell(12).setCellValue(candidate.debtTotal().doubleValue());
                row.createCell(13).setCellValue(candidate.sessions().stream()
                        .sorted(Comparator.comparing(com.cybermanager.domain.businessobjects.session.CafeSession::startedAt))
                        .map(session -> session.workstation() + " du " + csvValue(session.startedAt()) + " au " + csvValue(session.endedAt()))
                        .collect(Collectors.joining(" | ")));
                row.createCell(14).setCellValue(candidate.sales().stream()
                        .sorted(Comparator.comparing(Sale::soldAt))
                        .map(sale -> sale.type().name() + " " + csvValue(sale.soldAt()) + " " + sale.totalAmount().amount())
                        .collect(Collectors.joining(" | ")));
                row.createCell(15).setCellValue(candidate.debts().stream()
                        .sorted(Comparator.comparing(DebtRecord::createdAt))
                        .map(debt -> debt.status().name() + " " + csvValue(debt.createdAt()) + " " + debt.label() + " " + debt.amount().amount())
                        .collect(Collectors.joining(" | ")));
            }
            for (int index = 0; index < headers.length; index++) {
                sheet.autoSizeColumn(index);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (Exception exception) {
            throw new BusinessException(BusinessErrorType.CONFLICT, BusinessErrorCode.ARCHIVE_EXPORT_FAILED, "Archive XLSX export failed");
        }
    }

    private String archiveFileName(LocalDate startDate, LocalDate endDate, String type, String extension) {
        return "customers-archive-" + normalizedArchiveType(type) + "-" + startDate + "-to-" + endDate + "." + extension;
    }

    private void validateArchivePeriod(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.ARCHIVE_PERIOD_REQUIRED, "Archive period is required");
        }
        if (endDate.isBefore(startDate)) {
            throw new BusinessException(BusinessErrorType.VALIDATION, BusinessErrorCode.ARCHIVE_PERIOD_INVALID, "Archive end date must be after start date");
        }
    }

    private String csv(Object value) {
        return "\"" + csvValue(value).replace("\"", "\"\"") + "\"";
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

    private CustomerType requestedArchiveCustomerType(String type) {
        CustomerType result;

        if (type == null || type.isBlank()) {
            result = CustomerType.WALK_IN;
        } else {
            CustomerType requestedType = CustomerType.valueOf(type.toUpperCase());
            result = requestedType == CustomerType.SUBSCRIBER
                    ? CustomerType.SUBSCRIBER
                    : CustomerType.WALK_IN;
        }

        return result;
    }

    private String normalizedArchiveType(String type) {
        return type == null || type.isBlank() ? "walk_in" : type.toLowerCase();
    }

}
