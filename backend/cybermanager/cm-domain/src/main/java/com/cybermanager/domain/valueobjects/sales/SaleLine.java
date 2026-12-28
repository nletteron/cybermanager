package com.cybermanager.domain.valueobjects.sales;

import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.shared.VatRate;

import java.math.BigDecimal;
import java.util.Objects;

public record SaleLine(String label, int quantity, Money unitPrice, Money totalPrice, Money vatAmount) {

    public SaleLine(String label, int quantity, Money unitPrice, Money totalPrice) {
        this(label, quantity, unitPrice, totalPrice, null);
    }

    public SaleLine {
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("Sale line label is required");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be positive");
        }
        Objects.requireNonNull(unitPrice, "unit price is required");
        Objects.requireNonNull(totalPrice, "total price is required");
    }

    public static SaleLine withVatRate(String label, int quantity, Money unitPrice, Money totalPrice, BigDecimal vatRate) {
        return new SaleLine(label, quantity, unitPrice, totalPrice, VatRate.appliedTo(totalPrice, vatRate));
    }

}

