package com.cybermanager.domain.commands.session;

import com.cybermanager.domain.exceptions.DomainException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AdjustSessionTimeCommandTest {

    @Test
    void shouldAcceptZeroAsAnExplicitCorrection() {
        var command = new AdjustSessionTimeCommand(UUID.randomUUID(), 0, null);

        assertEquals(0, command.consumedSeconds());
        assertNull(command.creditBalanceMinutes());
    }

    @Test
    void shouldRejectAnEmptyOrInvalidCorrection() {
        var id = UUID.randomUUID();

        assertThrows(DomainException.class, () -> new AdjustSessionTimeCommand(id, null, null));
        assertThrows(DomainException.class, () -> new AdjustSessionTimeCommand(id, -1, null));
        assertThrows(DomainException.class, () -> new AdjustSessionTimeCommand(id, 604801, null));
        assertThrows(DomainException.class, () -> new AdjustSessionTimeCommand(id, null, -1));
    }

}
