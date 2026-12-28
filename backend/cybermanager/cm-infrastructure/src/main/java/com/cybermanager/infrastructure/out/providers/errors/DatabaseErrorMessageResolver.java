package com.cybermanager.infrastructure.out.providers.errors;

import com.cybermanager.infrastructure.abstracts.errors.ErrorDescriptor;
import com.cybermanager.infrastructure.abstracts.errors.InfrastructureErrorCode;
import com.cybermanager.infrastructure.abstracts.errors.resolvers.ErrorMessageInfrastructureResolver;
import com.cybermanager.infrastructure.out.entities.errors.ErrorCatalogJpaEntity;
import com.cybermanager.infrastructure.out.entities.errors.ErrorCatalogTypeJpa;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class DatabaseErrorMessageResolver implements ErrorMessageInfrastructureResolver {

    private static final int DEFAULT_BAD_REQUEST_STATUS = 400;
    private static final int DEFAULT_NOT_FOUND_STATUS = 404;
    private static final int DEFAULT_SERVER_ERROR_STATUS = 500;

    private final ErrorCatalogCache cache;

    public DatabaseErrorMessageResolver(ErrorCatalogCache cache) {
        this.cache = cache;
    }

    @Override
    public ErrorDescriptor resolve(InfrastructureErrorCode code) {
        return cache.findByDomainCode(code.name())
                .map(this::toDescriptor)
                .orElseGet(() -> new ErrorDescriptor(code.name(), code.name(), code.name(), toStatus(code), ErrorCatalogTypeJpa.TECHNICAL.name(), "unknown", Instant.now()));
    }

    private ErrorDescriptor toDescriptor(ErrorCatalogJpaEntity entry) {
        return new ErrorDescriptor(
                entry.getDomainCode(),
                entry.getErrorCode(),
                normalizeText(entry.getMessage()),
                entry.getHttpStatus(),
                entry.getType().name(),
                normalizeText(entry.getBoundedContext()),
                Instant.now()
        );
    }

    private int toStatus(InfrastructureErrorCode code) {
        return switch (code) {
            case BAD_REQUEST -> DEFAULT_BAD_REQUEST_STATUS;
            case INVALID_TOKEN -> 401;
            case ROUTE_NOT_FOUND -> DEFAULT_NOT_FOUND_STATUS;
            case METHOD_NOT_ALLOWED -> 405;
            case INTERNAL_ERROR, ERROR_CATALOG_LOAD_FAILED -> DEFAULT_SERVER_ERROR_STATUS;
        };
    }

    private String normalizeText(String value) {
        return value == null || value.isBlank() ? "" : value;
    }

}
