package com.cybermanager.api.dtos.session;

import java.math.BigDecimal;

public record AdjustSessionTimeRequest(BigDecimal consumedSeconds, BigDecimal creditBalanceMinutes) {

}
