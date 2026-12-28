package com.cybermanager.infrastructure.abstracts.errors;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InfrastructureExceptionTest {

    @Test
    void shouldExposeCodeAndMessageWithEmptyParameters() {
        InfrastructureException result = new InfrastructureException(InfrastructureErrorCode.INTERNAL_ERROR, "Message");

        assertEquals(InfrastructureErrorCode.INTERNAL_ERROR, result.code());
        assertEquals("Message", result.getMessage());
        assertEquals(Map.of(), result.parameters());
    }

    @Test
    void shouldUseEmptyParametersWhenNull() {
        InfrastructureException result = new InfrastructureException(InfrastructureErrorCode.INTERNAL_ERROR, "Message", null);

        assertEquals(Map.of(), result.parameters());
    }

    @Test
    void shouldProtectParametersFromModification() {
        Map<String, Object> parameters = new HashMap<>(Map.of("id", "42"));
        InfrastructureException result = new InfrastructureException(InfrastructureErrorCode.INTERNAL_ERROR, "Message", parameters);

        parameters.put("id", "changed");

        assertEquals(Map.of("id", "42"), result.parameters());
        assertThrows(UnsupportedOperationException.class, () -> result.parameters().put("id", "changed"));
    }

    @Test
    void shouldPreserveMetadataWhenSerialized() throws Exception {
        InfrastructureException original = new InfrastructureException(InfrastructureErrorCode.INTERNAL_ERROR, "Message {id}", Map.of("id", "42"));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(original);
        }

        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            InfrastructureException restored = (InfrastructureException) input.readObject();

            assertEquals(original.code(), restored.code());
            assertEquals(original.getMessage(), restored.getMessage());
            assertEquals(original.parameters(), restored.parameters());
            assertThrows(UnsupportedOperationException.class, () -> restored.parameters().put("id", "changed"));
        }
    }

}
