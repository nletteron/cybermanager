package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.ApplicationClassContractAssertions;
import com.cybermanager.domain.businessobjects.catalog.Category;
import com.cybermanager.domain.businessobjects.catalog.Product;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.commands.sales.CreateProductSaleCommand;
import com.cybermanager.domain.commands.sales.ProductSaleLineCommand;
import com.cybermanager.domain.ports.catalog.CategoryRepository;
import com.cybermanager.domain.ports.catalog.ProductRepository;
import com.cybermanager.domain.ports.customer.DebtRepository;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.ports.session.CafeSessionRepository;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CreateProductSaleUseCaseTest {

    @Test
    void shouldExposeSingleExecuteMethod() {
        ApplicationClassContractAssertions.assertSinglePublicExecuteMethod(CreateProductSaleUseCase.class);
    }

    @Test
    void shouldCaptureTheCategoryVatForTheEntireLineAtPurchase() {
        var sales = mock(SaleRepository.class);
        var products = mock(ProductRepository.class);
        var categories = mock(CategoryRepository.class);
        var category = Category.create("Boissons", "Boissons chaudes", new BigDecimal("20.00"));
        var product = Product.create("Café", Money.of("1.20"), category.id(), category.name(), "");
        var useCase = new CreateProductSaleUseCase(sales, products, categories, mock(DebtRepository.class), mock(CafeSessionRepository.class));
        when(products.findById(product.id())).thenReturn(Optional.of(product));
        when(categories.findById(category.id())).thenReturn(Optional.of(category));
        when(sales.save(any(Sale.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var sale = useCase.execute(new CreateProductSaleCommand("operator", Set.of("EMPLOYEE"), UUID.randomUUID(),
                null, List.of(new ProductSaleLineCommand(product.id().value(), 3)), false));

        assertEquals(new BigDecimal("3.60"), sale.totalAmount());
        verify(sales).save(argThat(saved -> saved.lines().getFirst().vatAmount().equals(Money.of("0.72"))));
    }

}
