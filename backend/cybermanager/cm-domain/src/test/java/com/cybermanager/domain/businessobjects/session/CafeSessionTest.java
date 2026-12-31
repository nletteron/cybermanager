package com.cybermanager.domain.businessobjects.session;

import com.cybermanager.domain.ContractTestSupport;
import com.cybermanager.domain.valueobjects.customer.CustomerId;
import com.cybermanager.domain.valueobjects.sales.ConnectionPrice;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CafeSessionTest {

    @Test
    void shouldExposeDeclaredContract() {
        ContractTestSupport.assertRecordContract(CafeSession.class);
    }

    @Test
    void shouldKeepTheCorrectedTimeAfterSettlementAndAccountForAlreadyDebitedMinutes() {
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var end = start.plusHours(1);
        var zero = Money.of("0");
        var adjusted = CafeSession.start(CustomerId.newId(), "PC", start)
                .pause(start.plusMinutes(15)).resume(start.plusMinutes(20))
                .stop(end, new ConnectionPrice(zero, zero), 55)
                .adjustTime(2701, 5);

        assertEquals(0, adjusted.billableMinutes(10));
        assertEquals(24, adjusted.creditAfterSettlement(10));
        var settled = adjusted.settle(zero, zero, end.plusMinutes(5));
        assertEquals(2701, settled.consumedSeconds());
        assertEquals(300, settled.pausedSeconds());
        assertEquals(start, settled.startedAt());
        assertEquals(end, settled.endedAt());
        assertEquals(5, settled.manualCreditMinutes());
    }

}
