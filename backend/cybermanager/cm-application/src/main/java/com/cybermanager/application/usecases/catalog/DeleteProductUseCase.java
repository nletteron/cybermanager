package com.cybermanager.application.usecases.catalog;

import com.cybermanager.application.services.shared.ActorSupport;
import com.cybermanager.domain.commands.catalog.DeleteProductCommand;
import com.cybermanager.domain.ports.catalog.ProductRepository;
import com.cybermanager.domain.valueobjects.catalog.ProductId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DeleteProductUseCase {

    private final ProductRepository productRepository;

    public DeleteProductUseCase(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public void execute(DeleteProductCommand command) {
        ActorSupport.requireAdmin(command.actorRoles());
        ProductId productId = new ProductId(command.productId());
        productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));
        productRepository.deleteById(productId);
    }

}
