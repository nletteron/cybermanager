package com.cybermanager.api.controllers.session;

import com.cybermanager.api.errors.ApiExceptionHandler;
import com.cybermanager.api.mappers.session.SessionApiMapper;
import com.cybermanager.application.usecases.session.AdjustSessionTimeUseCase;
import com.cybermanager.application.views.session.SessionView;
import com.cybermanager.domain.commands.session.AdjustSessionTimeCommand;
import com.cybermanager.infrastructure.abstracts.errors.ErrorDescriptor;
import com.cybermanager.infrastructure.abstracts.errors.InfrastructureErrorCode;
import com.cybermanager.infrastructure.abstracts.errors.resolvers.ErrorMessageDomainResolver;
import com.cybermanager.infrastructure.abstracts.errors.resolvers.ErrorMessageInfrastructureResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SessionControllerTest {

    private final AdjustSessionTimeUseCase adjustTime = mock(AdjustSessionTimeUseCase.class);
    private MockMvc mvc;

    @BeforeEach
    void configureMvc() {
        var infrastructureResolver = mock(ErrorMessageInfrastructureResolver.class);
        when(infrastructureResolver.resolve(InfrastructureErrorCode.BAD_REQUEST))
                .thenReturn(new ErrorDescriptor("BAD_REQUEST", "BAD_REQUEST", "Requête invalide.", 400, "TECHNICAL", "api", Instant.now()));
        var controller = new SessionController(null, null, null, null, null, null, null, null, null,
                new SessionApiMapper(), null, null, adjustTime);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new ApiExceptionHandler(mock(ErrorMessageDomainResolver.class), infrastructureResolver))
                .build();
    }

    @Test
    void shouldReturnTheRecalculatedSessionAfterAPartialUpdate() throws Exception {
        var id = UUID.randomUUID();
        var start = LocalDateTime.of(2026, 12, 31, 10, 0);
        var zero = BigDecimal.ZERO;
        var price = new BigDecimal("2.50");
        var command = new AdjustSessionTimeCommand(id, null, 5);
        when(adjustTime.execute(command)).thenReturn(new SessionView(id, UUID.randomUUID(), "Client", "SUBSCRIBER",
                5, 5, "PC", start, start.plusMinutes(10), false, false, 600, 10,
                price, zero, zero, price, zero, null, 5));

        mvc.perform(patch("/api/sessions/{id}/time", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"creditBalanceMinutes\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consumedSeconds").value(600))
                .andExpect(jsonPath("$.totalAmountDue").value(2.5))
                .andExpect(jsonPath("$.remainingMinutes").value(5));
        verify(adjustTime).execute(command);
    }

    @Test
    void shouldRejectAnUnreadableDuration() throws Exception {
        mvc.perform(patch("/api/sessions/{id}/time", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"consumedSeconds\":\"invalide\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adjustTime);
    }

}
