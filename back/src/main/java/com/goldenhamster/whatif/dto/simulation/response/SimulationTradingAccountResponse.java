package com.goldenhamster.whatif.dto.simulation.response;

import com.goldenhamster.whatif.entity.Account;
import java.math.BigDecimal;

public record SimulationTradingAccountResponse(
        BigDecimal availableBalance,
        BigDecimal lockedBalance
) {

    public static SimulationTradingAccountResponse from(Account account) {
        return new SimulationTradingAccountResponse(
                account.getAvailableBalance(),
                account.getLockedBalance()
        );
    }
}
