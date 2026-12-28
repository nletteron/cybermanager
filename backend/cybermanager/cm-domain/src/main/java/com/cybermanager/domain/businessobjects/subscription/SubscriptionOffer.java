package com.cybermanager.domain.businessobjects.subscription;

import com.cybermanager.domain.valueobjects.shared.Money;
import com.cybermanager.domain.valueobjects.shared.VatRate;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferId;
import com.cybermanager.domain.valueobjects.subscription.SubscriptionOfferStatus;

import java.math.BigDecimal;
import java.util.Objects;

public record SubscriptionOffer(
        SubscriptionOfferId id,
        String name,
        Money price,
        int includedMinutes,
        SubscriptionOfferStatus status,
        BigDecimal vatRate
) {

    public SubscriptionOffer(SubscriptionOfferId id, String name, Money price, int includedMinutes, SubscriptionOfferStatus status) {
        this(id, name, price, includedMinutes, status, null);
    }

    public SubscriptionOffer {
        Objects.requireNonNull(id, "id is required");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Subscription offer name is required");
        }
        Objects.requireNonNull(price, "price is required");
        if (includedMinutes <= 0) {
            throw new IllegalArgumentException("Included duration must be positive");
        }
        Objects.requireNonNull(status, "status is required");
        vatRate = VatRate.normalize(vatRate);
    }

    public static SubscriptionOffer create(String name, Money price, int includedMinutes) {
        return create(name, price, includedMinutes, null);
    }

    public static SubscriptionOffer create(String name, Money price, int includedMinutes, BigDecimal vatRate) {
        return new SubscriptionOffer(SubscriptionOfferId.newId(), name.trim(), price, includedMinutes, SubscriptionOfferStatus.ACTIVE, vatRate);
    }

    public SubscriptionOffer update(String name, Money price, int includedMinutes) {
        return update(name, price, includedMinutes, vatRate);
    }

    public SubscriptionOffer update(String name, Money price, int includedMinutes, BigDecimal vatRate) {
        return new SubscriptionOffer(id, name, price, includedMinutes, status, vatRate);
    }

    public SubscriptionOffer activate() {
        return new SubscriptionOffer(id, name, price, includedMinutes, SubscriptionOfferStatus.ACTIVE, vatRate);
    }

    public SubscriptionOffer deactivate() {
        return new SubscriptionOffer(id, name, price, includedMinutes, SubscriptionOfferStatus.INACTIVE, vatRate);
    }

}

