package com.cybermanager.domain.commands.session;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PaySessionAndCreateInvoiceCommand(
        UUID sessionId,
        BigDecimal amountPaid,
        List<UUID> subscriptionOfferIds,
        boolean createSubscriptionDebt,
        boolean withoutVat
) {

    public PaySessionAndCreateInvoiceCommand(UUID sessionId, BigDecimal amountPaid, List<UUID> subscriptionOfferIds,
                                             boolean createSubscriptionDebt) {
        this(sessionId, amountPaid, subscriptionOfferIds, createSubscriptionDebt, false);
    }

}
