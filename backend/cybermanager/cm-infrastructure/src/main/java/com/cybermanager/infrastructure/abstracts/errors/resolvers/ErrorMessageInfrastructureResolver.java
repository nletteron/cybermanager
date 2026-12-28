package com.cybermanager.infrastructure.abstracts.errors.resolvers;

import com.cybermanager.infrastructure.abstracts.errors.ErrorDescriptor;
import com.cybermanager.infrastructure.abstracts.errors.InfrastructureErrorCode;

public interface ErrorMessageInfrastructureResolver {

    ErrorDescriptor resolve(InfrastructureErrorCode code);

}
