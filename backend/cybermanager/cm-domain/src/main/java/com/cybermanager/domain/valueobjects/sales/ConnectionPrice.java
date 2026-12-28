package com.cybermanager.domain.valueobjects.sales;

import com.cybermanager.domain.valueobjects.shared.Money;

public record ConnectionPrice(Money grossPrice, Money vatAmount) {

}
