package com.cybermanager.infrastructure.abstracts.errors.resolvers;

import com.cybermanager.domain.exceptions.DomainException;
import com.cybermanager.infrastructure.abstracts.errors.ErrorDescriptor;

public interface ErrorMessageDomainResolver {

    ErrorDescriptor resolve(DomainException exception);

}
