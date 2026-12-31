package com.cybermanager.api.dtos.session;

import java.util.List;
import java.util.UUID;

public record GiftSessionRequest(List<UUID> subscriptionOfferIds) {

}
