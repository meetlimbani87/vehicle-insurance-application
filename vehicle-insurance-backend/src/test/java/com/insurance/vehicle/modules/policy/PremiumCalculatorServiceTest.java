package com.insurance.vehicle.modules.policy;

import com.insurance.vehicle.common.exception.BadRequestException;
import com.insurance.vehicle.modules.policy.controller.PremiumEstimateController;
import com.insurance.vehicle.modules.policy.service.PremiumCalculatorService;
import org.junit.jupiter.api.Test;

import java.time.Year;

import static org.junit.jupiter.api.Assertions.*;

class PremiumCalculatorServiceTest {

    private final PremiumCalculatorService calculator = new PremiumCalculatorService();
    private final String thisYear = String.valueOf(Year.now().getValue());

    @Test
    void baseRateTimesCoverageFactor_forANewVehicle() {
        assertEquals(15000, calculator.calculate("car", "comprehensive", thisYear));
        assertEquals(12000, calculator.calculate("car", "own-damage", thisYear));
        assertEquals(10000, calculator.calculate("car", "third-party", thisYear));
        assertEquals(4500, calculator.calculate("two-wheeler", "comprehensive", thisYear));
        assertEquals(27000, calculator.calculate("suv", "comprehensive", thisYear));
        assertEquals(21000, calculator.calculate("commercial", "comprehensive", thisYear));
    }

    @Test
    void ageSurchargeStartsAfterFiveYears() {
        int base = calculator.calculate("car", "comprehensive", thisYear);
        assertEquals(base, calculator.calculate("car", "comprehensive", String.valueOf(Year.now().getValue() - 5)));
        assertEquals(base + 300, calculator.calculate("car", "comprehensive", String.valueOf(Year.now().getValue() - 6)));
        assertEquals(base + 3000, calculator.calculate("car", "comprehensive", String.valueOf(Year.now().getValue() - 15)));
    }

    @Test
    void estimateEndpoint_returnsTheSameFigureTheBackendChargesAtCreation() {
        PremiumEstimateController controller = new PremiumEstimateController(calculator);
        var body = controller.estimate("suv", "comprehensive", thisYear).getBody();
        assertEquals(calculator.calculate("suv", "comprehensive", thisYear), body.get("premium"));
    }

    @Test
    void estimateEndpoint_rejectsBadInput() {
        PremiumEstimateController controller = new PremiumEstimateController(calculator);
        assertThrows(BadRequestException.class, () -> controller.estimate("boat", "comprehensive", thisYear));
        assertThrows(BadRequestException.class, () -> controller.estimate("car", "everything", thisYear));
        assertThrows(BadRequestException.class, () -> controller.estimate("car", "comprehensive", "22"));
        assertThrows(BadRequestException.class, () -> controller.estimate("car", "comprehensive", "abcd"));
        assertThrows(BadRequestException.class, () -> controller.estimate("car", "comprehensive", String.valueOf(Year.now().getValue() + 5)));
    }
}
