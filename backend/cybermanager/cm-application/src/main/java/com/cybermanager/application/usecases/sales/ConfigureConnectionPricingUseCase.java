package com.cybermanager.application.usecases.sales;

import com.cybermanager.application.services.shared.ActorSupport;
import com.cybermanager.application.services.shared.BusinessException;
import com.cybermanager.application.views.sales.ConnectionPricingView;
import com.cybermanager.application.views.sales.PricingTierView;
import com.cybermanager.domain.businessobjects.sales.ConnectionPricingRule;
import com.cybermanager.domain.commands.sales.ConfigureConnectionPricingCommand;
import com.cybermanager.domain.exceptions.BusinessErrorCode;
import com.cybermanager.domain.exceptions.BusinessErrorType;
import com.cybermanager.domain.ports.sales.ConnectionPricingRepository;
import com.cybermanager.domain.valueobjects.sales.ConnectionPricingTier;
import com.cybermanager.domain.valueobjects.shared.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ConfigureConnectionPricingUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConfigureConnectionPricingUseCase.class);

    private final ConnectionPricingRepository pricingRepository;

    public ConfigureConnectionPricingUseCase(ConnectionPricingRepository pricingRepository) {

        this.pricingRepository = pricingRepository;
    }

    public ConnectionPricingView execute(ConfigureConnectionPricingCommand command) {
        ActorSupport.requireAdmin(command.actorRoles());
        if (command.tiers() == null || command.tiers().isEmpty()) {
            throw new BusinessException(
                    BusinessErrorType.VALIDATION,
                    BusinessErrorCode.CONNECTION_PRICING_TIERS_REQUIRED,
                    "At least one connection pricing tier is required"
            );
        }
        var tiers = command.tiers().stream()
                .map(tier -> new ConnectionPricingTier(
                        tier.hours() * 60 + tier.minutes(),
                        new Money(tier.price()),
                        tier.vatRate()
                ))
                .toList();
        var rule = pricingRepository.save(new ConnectionPricingRule(tiers));
        LOGGER.info("Connection pricing updated tierCount={}", tiers.size());
        return toPricingView(rule);
    }

    private ConnectionPricingView toPricingView(ConnectionPricingRule rule) {
        return new ConnectionPricingView(rule.tiers().stream()
                .map(this::toPricingTierView)
                .toList());
    }

    private PricingTierView toPricingTierView(ConnectionPricingTier tier) {
        return new PricingTierView(
                tier.id(),
                tier.durationMinutes() / 60,
                tier.durationMinutes() % 60,
                tier.durationMinutes(),
                tier.price().amount(),
                tier.createdAt(),
                tier.updatedAt(),
                tier.vatRate()
        );
    }

}
