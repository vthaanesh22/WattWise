package com.wattwise.service;

import com.wattwise.model.BudgetAlert;
import com.wattwise.model.BudgetApplianceBreakdown;
import com.wattwise.model.BudgetOptimizationSuggestion;
import com.wattwise.model.CategorizedApplianceRequest;
import com.wattwise.model.EnergyBudgetRequest;
import com.wattwise.model.EnergyBudgetResult;
import com.wattwise.model.SavingsRequest;
import com.wattwise.model.SavingsResult;
import com.wattwise.util.JsonCodec;

import java.util.List;

/**
 * Dependency-free unit tests for {@link EnergyBudgetService} and budget JSON serialization.
 */
public final class EnergyBudgetServiceTest {

    private final EnergyCalculatorService calculator = new EnergyCalculatorService();
    private final EnergyBudgetService budgetService = new EnergyBudgetService(calculator);

    public static void main(String[] args) {
        EnergyBudgetServiceTest suite = new EnergyBudgetServiceTest();
        suite.testBudgetCalculationsBelowEqualAboveZeroAndHigh();
        suite.testCalendarAwareForecastAcrossMonthLengths();
        suite.testApplianceBreakdownSortingAndContribution();
        suite.testAlertThresholds69_70_89_90_99_100_Above100();
        suite.testOptimizationSuggestionsMatchSavingsService();
        suite.testScheduledModeAndValidationErrors();
        suite.testJsonCodecRoundTrip();
        System.out.println("ALL 7 EnergyBudgetServiceTest suites PASSED.");
    }

    private List<CategorizedApplianceRequest> sampleHousehold() {
        // AC: 1500W * 8h = 12 kWh/day -> 360 kWh/mo -> ₹2700/mo
        // Fridge: 200W * 24h = 4.8 kWh/day -> 144 kWh/mo -> ₹1080/mo
        // Total: 16.8 kWh/day (₹126/day), 504 kWh/mo (₹3780/mo)
        return List.of(
                new CategorizedApplianceRequest("Refrigerator", "Kitchen", 200, 24),
                new CategorizedApplianceRequest("Air Conditioner", "Cooling", 1500, 8)
        );
    }

    private void testBudgetCalculationsBelowEqualAboveZeroAndHigh() {
        EnergyBudgetResult below = budgetService.analyzeBudget(
                new EnergyBudgetRequest(2500.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold()));
        assertClose(3780.0, below.estimatedMonthlyCost(), "Estimated monthly cost");
        assertClose(-1280.0, below.budgetRemaining(), "Remaining when budget < cost");
        assertClose(151.2, below.utilizationPercent(), "Utilization when budget < cost");
        assertEquals("BUDGET_EXCEEDED", below.alert().statusCode(), "Budget < cost must trigger BUDGET_EXCEEDED");

        EnergyBudgetResult equal = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3780.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold()));
        assertClose(0.0, equal.budgetRemaining(), "Remaining when budget == cost");
        assertClose(100.0, equal.utilizationPercent(), "Utilization when budget == cost");
        assertEquals("BUDGET_EXCEEDED", equal.alert().statusCode(), "100% utilization must trigger BUDGET_EXCEEDED");

        EnergyBudgetResult above = budgetService.analyzeBudget(
                new EnergyBudgetRequest(5000.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold()));
        assertClose(1220.0, above.budgetRemaining(), "Remaining when budget > cost");
        assertClose(75.6, above.utilizationPercent(), "Utilization when budget > cost");
        assertEquals("APPROACHING_LIMIT", above.alert().statusCode(), "75.6% must trigger APPROACHING_LIMIT");

        EnergyBudgetResult high = budgetService.analyzeBudget(
                new EnergyBudgetRequest(100000.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold()));
        assertClose(96220.0, high.budgetRemaining(), "Remaining for very high budget");
        assertClose(3.78, high.utilizationPercent(), "Utilization for very high budget");
        assertEquals("WITHIN_BUDGET", high.alert().statusCode(), "3.78% must trigger WITHIN_BUDGET");

        assertThrows(IllegalArgumentException.class,
                () -> budgetService.analyzeBudget(new EnergyBudgetRequest(0.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold())),
                "Zero budget must fail");
        assertThrows(IllegalArgumentException.class,
                () -> budgetService.analyzeBudget(new EnergyBudgetRequest(-500.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold())),
                "Negative budget must fail");
        assertThrows(IllegalArgumentException.class,
                () -> budgetService.analyzeBudget(new EnergyBudgetRequest(Double.NaN, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold())),
                "NaN budget must fail");
    }

    private void testCalendarAwareForecastAcrossMonthLengths() {
        // Daily cost = ₹126.00; Budget = ₹3800.00 (30-day bill ₹3780 is within, 31-day Dec ₹3906 exceeds!)
        EnergyBudgetResult febNonLeap = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3800.0, 7.5, "2026-02", "HOUSEHOLD", sampleHousehold()));
        assertEquals(28, febNonLeap.daysInMonth(), "Feb 2026 has 28 days");
        assertClose(3528.0, febNonLeap.projectedMonthlyCost(), "126 * 28 = 3528");
        assertClose(0.0, febNonLeap.potentialOverspendingAmount(), "No overspending in Feb 2026");

        EnergyBudgetResult febLeap = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3800.0, 7.5, "2024-02", "HOUSEHOLD", sampleHousehold()));
        assertEquals(29, febLeap.daysInMonth(), "Feb 2024 leap year has 29 days");
        assertClose(3654.0, febLeap.projectedMonthlyCost(), "126 * 29 = 3654");

        EnergyBudgetResult nov = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3800.0, 7.5, "2026-11", "HOUSEHOLD", sampleHousehold()));
        assertEquals(30, nov.daysInMonth(), "Nov 2026 has 30 days");
        assertClose(3780.0, nov.projectedMonthlyCost(), "126 * 30 = 3780");

        EnergyBudgetResult dec = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3800.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold()));
        assertEquals(31, dec.daysInMonth(), "Dec 2026 has 31 days");
        assertClose(3906.0, dec.projectedMonthlyCost(), "126 * 31 = 3906");
        assertClose(-106.0, dec.projectedRemainingBudget(), "3800 - 3906 = -106");
        assertClose(106.0, dec.potentialOverspendingAmount(), "Overspending amount = 106");
        assertEquals("BUDGET_EXCEEDED", dec.projectedStatusCode(), "Projected status exceeds budget in 31-day month");
        assertTrue(dec.forecastBasisLabel().contains("No Historical Meter Data"), "Must disclose baseline basis");
        assertTrue(dec.forecastNote().contains("not a historical meter trend prediction"), "Must disclose no meter data");
    }

    private void testApplianceBreakdownSortingAndContribution() {
        List<CategorizedApplianceRequest> appliances = List.of(
                new CategorizedApplianceRequest("Ceiling Fan", "Cooling", 75, 10),      // ₹168.75/mo
                new CategorizedApplianceRequest("LED Lights", "Lighting", 40, 6),       // ₹54.00/mo
                new CategorizedApplianceRequest("Air Conditioner", "Cooling", 1500, 6), // ₹2025.00/mo
                new CategorizedApplianceRequest("Refrigerator", "Kitchen", 200, 24)     // ₹1080.00/mo
        );

        EnergyBudgetResult res = budgetService.analyzeBudget(
                new EnergyBudgetRequest(4000.0, 7.5, "2026-12", "HOUSEHOLD", appliances));

        List<BudgetApplianceBreakdown> rows = res.applianceBreakdown();
        assertEquals(4, rows.size(), "All 4 appliances included");
        assertEquals("Air Conditioner", rows.get(0).applianceName(), "Rank 1 highest cost");
        assertTrue(rows.get(0).highestCost(), "Highest cost highlighted");
        assertEquals("Refrigerator", rows.get(1).applianceName(), "Rank 2");
        assertTrue(!rows.get(1).highestCost(), "Non-highest not flagged");
        assertEquals("Ceiling Fan", rows.get(2).applianceName(), "Rank 3");
        assertEquals("LED Lights", rows.get(3).applianceName(), "Rank 4 lowest cost");

        double sumPct = rows.stream().mapToDouble(BudgetApplianceBreakdown::costContributionPercent).sum();
        assertTrue(Math.abs(sumPct - 100.0) < 0.05, "Contribution percentages sum to ~100%");
    }

    private void testAlertThresholds69_70_89_90_99_100_Above100() {
        // Single appliance: 1000W * 10h = 10 kWh/day * 30 = 300 kWh/mo @ ₹10/kWh = ₹3000/mo
        List<CategorizedApplianceRequest> unitLoad = List.of(
                new CategorizedApplianceRequest("Heater", "Other", 1000, 10)
        );
        // utilization = (3000 / budget) * 100 -> budget = 300000 / targetPct
        assertAlertForUtilization(unitLoad, 3000.0 / 0.69, "WITHIN_BUDGET", "Within Budget");
        assertAlertForUtilization(unitLoad, 3000.0 / 0.70, "APPROACHING_LIMIT", "Approaching Budget Limit");
        assertAlertForUtilization(unitLoad, 3000.0 / 0.89, "APPROACHING_LIMIT", "Approaching Budget Limit");
        assertAlertForUtilization(unitLoad, 3000.0 / 0.90, "BUDGET_WARNING", "Budget Warning");
        assertAlertForUtilization(unitLoad, 3000.0 / 0.99, "BUDGET_WARNING", "Budget Warning");
        assertAlertForUtilization(unitLoad, 3000.0 / 1.00, "BUDGET_EXCEEDED", "Budget Exceeded");
        assertAlertForUtilization(unitLoad, 2000.0, "BUDGET_EXCEEDED", "Budget Exceeded"); // 150%
    }

    private void assertAlertForUtilization(
            List<CategorizedApplianceRequest> appliances,
            double budget,
            String expectedCode,
            String expectedTitle) {
        EnergyBudgetResult res = budgetService.analyzeBudget(
                new EnergyBudgetRequest(budget, 10.0, "2026-12", "HOUSEHOLD", appliances));
        BudgetAlert alert = res.alert();
        assertEquals(expectedCode, alert.statusCode(), "Expected alert code at utilization " + res.utilizationPercent());
        assertEquals(expectedTitle, alert.title(), "Expected alert title at utilization " + res.utilizationPercent());
    }

    private void testOptimizationSuggestionsMatchSavingsService() {
        EnergyBudgetResult res = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3000.0, 7.5, "2026-12", "HOUSEHOLD", sampleHousehold()));

        assertTrue(!res.optimizationSuggestions().isEmpty(), "Should produce optimization suggestions");
        for (BudgetOptimizationSuggestion s : res.optimizationSuggestions()) {
            double watts = s.applianceName().equals("Air Conditioner") ? 1500.0 : 200.0;
            SavingsResult expected = calculator.simulateSavings(new SavingsRequest(
                    s.applianceName(), watts, s.currentHoursPerDay(), s.suggestedHoursPerDay(), 7.5));
            assertClose(expected.originalMonthlyCost(), s.currentMonthlyCost(), "Current cost matches SavingsService");
            assertClose(expected.reducedMonthlyCost(), s.estimatedRevisedMonthlyCost(), "Revised cost matches SavingsService");
            assertClose(expected.monthlyCostSaved(), s.potentialMonthlySavings(), "Savings match SavingsService");
            assertTrue(s.explanation().contains("not yet applied"), "Must not claim suggestions are already applied");
        }
    }

    private void testScheduledModeAndValidationErrors() {
        // Unscheduled Ceiling Fan passed as 0 hours in SCHEDULED mode
        List<CategorizedApplianceRequest> scheduled = List.of(
                new CategorizedApplianceRequest("Refrigerator", "Kitchen", 200, 24),
                new CategorizedApplianceRequest("Air Conditioner", "Cooling", 1500, 6),
                new CategorizedApplianceRequest("Ceiling Fan", "Cooling", 75, 0)
        );
        EnergyBudgetResult res = budgetService.analyzeBudget(
                new EnergyBudgetRequest(3500.0, 7.5, "2026-12", "SCHEDULED", scheduled));
        assertEquals("SCHEDULED", res.calculationMode(), "Mode must be SCHEDULED");
        assertEquals("Valid Smart Schedule Allocation", res.calculationBasisLabel(), "Basis label");
        assertClose(3105.0, res.estimatedMonthlyCost(), "Scheduled monthly cost = 13.8 * 30 * 7.5 = 3105");

        assertThrows(IllegalArgumentException.class,
                () -> budgetService.analyzeBudget(new EnergyBudgetRequest(3500.0, 7.5, "2026-13", "HOUSEHOLD", scheduled)),
                "Invalid month must fail");
        assertThrows(IllegalArgumentException.class,
                () -> budgetService.analyzeBudget(new EnergyBudgetRequest(3500.0, 7.5, "2026-12", "INVALID", scheduled)),
                "Invalid mode must fail");
    }

    private void testJsonCodecRoundTrip() {
        String json = "{\"monthlyBudget\":3500,\"tariffPerKwh\":7.5,\"budgetMonth\":\"2026-12\",\"calculationMode\":\"HOUSEHOLD\",\"appliances\":[{\"applianceName\":\"Air Conditioner\",\"category\":\"Cooling\",\"powerWatts\":1500,\"hoursPerDay\":8}]}";
        EnergyBudgetRequest req = JsonCodec.parseEnergyBudgetRequest(json);
        EnergyBudgetResult res = budgetService.analyzeBudget(req);
        String out = JsonCodec.toJson(res);
        assertTrue(out.contains("\"monthlyBudget\":3500.0"), "Serialized JSON contains monthlyBudget");
        assertTrue(out.contains("\"daysInMonth\":31"), "Serialized JSON contains daysInMonth");
        assertTrue(out.contains("\"statusCode\":\"APPROACHING_LIMIT\""), "Serialized JSON contains alert statusCode");
        assertTrue(out.contains("\"applianceBreakdown\":["), "Serialized JSON contains applianceBreakdown");
        assertTrue(out.contains("\"optimizationSuggestions\":["), "Serialized JSON contains optimizationSuggestions");
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Assertion failed (" + message + "): expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertClose(double expected, double actual, String message) {
        if (Math.abs(expected - actual) > 1e-4) {
            throw new AssertionError("Assertion failed (" + message + "): expected=" + expected + ", actual=" + actual);
        }
    }

    private static <T extends Throwable> T assertThrows(Class<T> type, Runnable action, String message) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
            throw new AssertionError("Expected " + type.getSimpleName() + " (" + message + "), got " + t, t);
        }
        throw new AssertionError("Expected " + type.getSimpleName() + " to be thrown: " + message);
    }
}
