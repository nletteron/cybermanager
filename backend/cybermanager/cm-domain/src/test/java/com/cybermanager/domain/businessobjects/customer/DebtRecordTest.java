package com.cybermanager.domain.businessobjects.customer;

import com.cybermanager.domain.ContractTestSupport;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.exceptions.DomainException;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DebtRecordTest {

    @Test
    void shouldExposeDeclaredContract() {
        ContractTestSupport.assertRecordContract(DebtRecord.class);
    }

    @Test
    void shouldRetainSaleIdentityWhenSettlingWithoutMatchingOtherIdenticalSales() {
        SaleId saleId = SaleId.newId();
        var debt = DebtRecord.createForSale(CustomerId.newId(), "Produit 1", Money.of("2"), LocalDateTime.now(), saleId.value());

        assertTrue(debt.isForSale(saleId));
        assertFalse(debt.isForSale(SaleId.newId()));
        assertEquals(saleId.value(), debt.settle(LocalDateTime.now(), "Reglee").saleId());
        assertThrows(NullPointerException.class, () -> DebtRecord.createForSale(debt.customerId(), "Produit", Money.of("2"), LocalDateTime.now(), null));
    }

    @Test
    void shouldPreserveTheAmountAndSaleWhenTheGiftLabelExceedsTheDebtColumn() {
        var amount = Money.of("4");
        var line = new SaleLine("Café".repeat(60), 1, amount, amount);
        var soldAt = LocalDateTime.of(2026, 12, 30, 12, 0);
        var sale = Sale.create(CustomerId.newId(), SaleType.PRODUCTS, soldAt, List.of(line, line), amount.add(amount));

        var gift = DebtRecord.giftForSale(sale, soldAt.plusMinutes(5));

        assertEquals(255, gift.label().length());
        assertEquals(DebtStatus.GIFT, gift.status());
        assertEquals(sale.totalAmount(), gift.amount());
        assertTrue(gift.isForSale(sale.id()));
        assertThrows(DomainException.class, () -> gift.settle(soldAt.plusMinutes(6), ""));
    }

}
