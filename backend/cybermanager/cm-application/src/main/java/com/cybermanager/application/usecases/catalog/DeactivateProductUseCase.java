package com.cybermanager.application.usecases.catalog;

import com.cybermanager.application.services.shared.ActorSupport;
import com.cybermanager.application.views.catalog.ProductView;
import com.cybermanager.domain.businessobjects.catalog.Product;
import com.cybermanager.domain.commands.catalog.DeactivateProductCommand;
import com.cybermanager.domain.ports.catalog.ProductRepository;
import com.cybermanager.domain.valueobjects.catalog.ProductId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DeactivateProductUseCase {

    private final ProductRepository productRepository;

    public DeactivateProductUseCase(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    public ProductView execute(DeactivateProductCommand command) {
        ActorSupport.requireAdmin(command.actorRoles());
        Product product = productRepository.findById(new ProductId(command.productId()))
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));
        return toView(productRepository.save(product.deactivate()));
    }

    private ProductView toView(Product product) {
        return new ProductView(product.id().value(), product.name(), product.price().amount(), product.categoryId() == null ? null : product.categoryId().value(), product.category(), product.description(), product.status().name());
    }

}
