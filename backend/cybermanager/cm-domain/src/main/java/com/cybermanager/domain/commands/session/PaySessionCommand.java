package com.cybermanager.domain.commands.session;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record PaySessionCommand(
        UUID sessionId,
        BigDecimal amountPaid,
        List<UUID> subscriptionOfferIds,
        boolean createSubscriptionDebt,
        boolean withoutVat,
        boolean gift
) {

    public PaySessionCommand(UUID sessionId, BigDecimal amountPaid, List<UUID> subscriptionOfferIds,
                             boolean createSubscriptionDebt) {
        this(sessionId, amountPaid, subscriptionOfferIds, createSubscriptionDebt, false, false);
    }

    public PaySessionCommand(UUID sessionId, BigDecimal amountPaid, List<UUID> subscriptionOfferIds,
                             boolean createSubscriptionDebt, boolean withoutVat) {
        this(sessionId, amountPaid, subscriptionOfferIds, createSubscriptionDebt, withoutVat, false);
    }

}
