package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.sales.SaleLineView;
import com.cybermanager.application.views.sales.SaleView;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.queries.sales.GetSaleDetailsQuery;
import com.cybermanager.domain.valueobjects.sales.SaleId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class GetSaleDetailsUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(GetSaleDetailsUseCase.class);

    private final SaleRepository saleRepository;

    public GetSaleDetailsUseCase(SaleRepository saleRepository) {

        this.saleRepository = saleRepository;
    }

    @Transactional(readOnly = true)
    public SaleView execute(GetSaleDetailsQuery query) {
        LOGGER.debug("Loading sale details saleId={}", query.saleId());
        return saleRepository.findById(new SaleId(query.saleId())).map(this::toView)
                .orElseThrow(() -> new BusinessException(BusinessErrorType.NOT_FOUND, BusinessErrorCode.SALE_NOT_FOUND, "Sale not found"));
    }

    private SaleView toView(Sale sale) {
        return new SaleView(
                sale.id().value(),
                sale.customerId().value(),
                sale.type().name(),
                sale.soldAt(),
                sale.lines().stream().map(line -> new SaleLineView(line.label(), line.quantity(), line.unitPrice().amount(), line.totalPrice().amount())).toList(),
                sale.totalAmount().amount()
        );
    }

}
