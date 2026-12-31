package com.cybermanager.domain.businessobjects.customer;

import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.exceptions.DomainException;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.DebtId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import com.cybermanager.domain.valueobjects.shared.Money;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

public record DebtRecord(
        DebtId id,
        CustomerId customerId,
        String label,
        String comment,
        Money amount,
        DebtStatus status,
        LocalDateTime createdAt,
        LocalDateTime settledAt,
        UUID saleId
) {

    private static final int MAX_LABEL_LENGTH = 255;

    public DebtRecord {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(customerId, "customerId is required");
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("Debt label is required");
        }
        comment = comment == null ? "" : comment.trim();
        Objects.requireNonNull(amount, "amount is required");
        Objects.requireNonNull(status, "status is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }

    public DebtRecord(DebtId id, CustomerId customerId, String label, String comment, Money amount,
                      DebtStatus status, LocalDateTime createdAt, LocalDateTime settledAt) {
        this(id, customerId, label, comment, amount, status, createdAt, settledAt, null);
    }

    public static DebtRecord create(CustomerId customerId, String label, Money amount, LocalDateTime createdAt) {
        return new DebtRecord(DebtId.newId(), customerId, label.trim(), "", amount, DebtStatus.OPEN, createdAt, null);
    }

    public static DebtRecord createForSale(CustomerId customerId, String label, Money amount, LocalDateTime createdAt, UUID saleId) {
        return new DebtRecord(DebtId.newId(), customerId, label.trim(), "", amount, DebtStatus.OPEN, createdAt, null,
                Objects.requireNonNull(saleId, "saleId is required"));
    }

    public static DebtRecord giftForSale(Sale sale, LocalDateTime offeredAt) {
        String label = sale.lines().stream()
                .map(line -> line.quantity() + " x " + line.label())
                .collect(Collectors.joining(", "));
        if (label.codePointCount(0, label.length()) > MAX_LABEL_LENGTH) {
            label = label.substring(0, label.offsetByCodePoints(0, MAX_LABEL_LENGTH - 1)) + "…";
        }
        return createForSale(sale.customerId(), label, sale.totalAmount(), sale.soldAt(), sale.id().value())
                .offer(offeredAt);
    }

    public boolean isForSale(SaleId id) {
        return saleId != null && saleId.equals(id.value());
    }

    public DebtRecord settle(LocalDateTime settledAt, String comment) {
        if (status == DebtStatus.GIFT) {
            throw new DomainException(BusinessErrorType.CONFLICT, BusinessErrorCode.DEBT_ALREADY_SETTLED, "A gift cannot be collected");
        }
        return new DebtRecord(id, customerId, label, comment, amount, DebtStatus.SETTLED, createdAt, settledAt, saleId);
    }

    public DebtRecord offer(LocalDateTime offeredAt) {
        if (status == DebtStatus.SETTLED) {
            throw new DomainException(BusinessErrorType.CONFLICT, BusinessErrorCode.DEBT_ALREADY_SETTLED, "A settled debt cannot be offered");
        }
        return status == DebtStatus.GIFT ? this
                : new DebtRecord(id, customerId, label, comment, amount, DebtStatus.GIFT, createdAt,
                        Objects.requireNonNull(offeredAt), saleId);
    }

}
