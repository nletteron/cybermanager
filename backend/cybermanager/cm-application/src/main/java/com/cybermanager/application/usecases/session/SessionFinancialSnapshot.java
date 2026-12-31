package com.cybermanager.application.usecases.session;

import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.valueobjects.shared.Money;

import java.math.BigDecimal;
import java.util.List;

record SessionFinancialSnapshot(
        Money connectionAmount,
        Money purchasesAmount,
        Money openDebtAmount,
        BigDecimal payablePurchasesAmount,
        Money totalAmountDue,
        Money totalPaidAmount,
        Money connectionVatAmount,
        List<Sale> payableSales
) {

    SessionFinancialSnapshot(Money connectionAmount, Money purchasesAmount, Money openDebtAmount,
                             BigDecimal payablePurchasesAmount, Money totalAmountDue, Money totalPaidAmount) {
        this(connectionAmount, purchasesAmount, openDebtAmount, payablePurchasesAmount, totalAmountDue, totalPaidAmount, null, List.of());
    }

}

