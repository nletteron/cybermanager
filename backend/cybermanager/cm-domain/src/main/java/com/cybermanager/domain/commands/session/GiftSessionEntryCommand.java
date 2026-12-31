package com.cybermanager.domain.commands.session;

import java.util.UUID;

public record GiftSessionEntryCommand(UUID sessionId, UUID saleId, UUID debtId) {

}
