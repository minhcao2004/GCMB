package com.gcmb.backend.booking.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BookingPricingServiceDepositTest {

    @ParameterizedTest(name = "{0} | bao gia {1} VND -> coc {2} VND")
    @CsvSource({
        "BKM-024, 192000, 58000",
        "DPM-001, 100000, 30000",
        "DPM-002, 99999, 30000",
        "DPM-002, 100001, 31000"
    })
    void roundsRequiredDepositUpToWholeThousand(String caseId, BigDecimal quote, BigDecimal expectedDeposit) {
        assertThat(BookingPricingService.depositFor(quote))
                .as("%s deposit for quote %s VND", caseId, quote)
                .isEqualByComparingTo(expectedDeposit);
    }
}
