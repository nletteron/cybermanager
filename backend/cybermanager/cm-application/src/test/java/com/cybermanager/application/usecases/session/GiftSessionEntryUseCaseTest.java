package com.cybermanager.application.usecases.session;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.domain.businessobjects.customer.DebtRecord;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.businessobjects.session.CafeSession;
import com.cybermanager.domain.commands.session.GiftSessionEntryCommand;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.customer.DebtStatus;
import com.cybermanager.domain.valueobjects.sales.SaleLine;
import com.cybermanager.domain.valueobjects.sales.SaleType;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GiftSessionEntryUseCaseTest {

    private final CafeSessionRepository sessions = mock(CafeSessionRepository.class);
    private final SaleRepository sales = mock(SaleRepository.class);
    private final DebtRepository debts = mock(DebtRepository.class);
    private final GiftSessionEntryUseCase useCase = new GiftSessionEntryUseCase(sessions, sales, debts);
    private final LocalDateTime start = LocalDateTime.of(2026, 12, 30, 12, 0);
    private final CafeSession session = CafeSession.start(CustomerId.newId(), "SESSION", start);

    @BeforeEach
    void setUp() {
        when(sessions.findByIdForUpdate(session.id())).thenReturn(Optional.of(session));
    }

    @Test
    void shouldRecordAnOfferedPurchaseOnlyOnce() {
        var amount = Money.of("3");
        var sale = Sale.create(session.customerId(), session.id().value(), SaleType.PRODUCTS, start.plusMinutes(1),
                List.of(new SaleLine("Cafe", 1, amount, amount, Money.of("0.60"))), amount);
        var recordedGift = DebtRecord.giftForSale(sale, start.plusMinutes(2));
        when(sales.findById(sale.id())).thenReturn(Optional.of(sale));
        when(debts.findCurrentBySaleIdForUpdate(sale.id())).thenReturn(Optional.empty()).thenReturn(Optional.of(recordedGift));
        var command = new GiftSessionEntryCommand(session.id().value(), sale.id().value(), null);

        useCase.execute(command);
        useCase.execute(command);

        verify(sales).findById(sale.id());
        verify(debts).save(argThat(debt -> debt.status() == DebtStatus.GIFT && debt.amount().equals(amount)
                && debt.saleId().equals(sale.id().value())));
    }

    @Test
    void shouldKeepTheOriginalDebtIdentifierAndAmountWhenOfferingIt() {
        var debt = DebtRecord.create(session.customerId(), "Cafe", Money.of("3"), start.minusDays(1));
        when(debts.findByIdForUpdate(debt.id())).thenReturn(Optional.of(debt));

        useCase.execute(new GiftSessionEntryCommand(session.id().value(), null, debt.id().value()));

        verify(debts).save(argThat(saved -> saved.status() == DebtStatus.GIFT && saved.id().equals(debt.id())
                && saved.amount().equals(debt.amount()) && saved.createdAt().equals(debt.createdAt())));
        verifyNoInteractions(sales);
    }

    @Test
    void shouldRejectADebtFromAnotherCustomer() {
        var debt = DebtRecord.create(CustomerId.newId(), "Cafe", Money.of("3"), start);
        when(debts.findByIdForUpdate(debt.id())).thenReturn(Optional.of(debt));

        assertThrows(BusinessException.class, () -> useCase.execute(
                new GiftSessionEntryCommand(session.id().value(), null, debt.id().value())));
        verifyNoInteractions(sales);
    }

}
