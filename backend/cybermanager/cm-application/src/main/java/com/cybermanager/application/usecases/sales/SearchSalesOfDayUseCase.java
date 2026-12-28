package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.views.sales.SaleLineView;
import com.cybermanager.application.views.sales.SaleView;
import com.cybermanager.domain.businessobjects.sales.Sale;
import com.cybermanager.domain.ports.sales.SaleRepository;
import com.cybermanager.domain.queries.sales.SearchSalesOfDayQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class SearchSalesOfDayUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(SearchSalesOfDayUseCase.class);

    private final SaleRepository saleRepository;

    public SearchSalesOfDayUseCase(SaleRepository saleRepository) {

        this.saleRepository = saleRepository;
    }

    @Transactional(readOnly = true)
    public List<SaleView> execute(SearchSalesOfDayQuery query) {
        LocalDate date = query.date() == null ? LocalDate.now() : query.date();
        var sales = saleRepository.findByDay(date).stream().map(this::toView).toList();
        LOGGER.debug("Sales of day loaded date={} count={}", date, sales.size());
        return sales;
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
