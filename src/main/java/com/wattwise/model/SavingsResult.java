package com.wattwise.model;

/**
 * Energy and monetary savings simulation result returned by {@code POST /api/savings}.
 */
public record SavingsResult(
        String applianceName,
        double powerWatts,
        double currentHoursPerDay,
        double targetHoursPerDay,
        double tariffPerKwh,
        double originalDailyKwh,
        double reducedDailyKwh,
        double originalMonthlyKwh,
        double reducedMonthlyKwh,
        double originalYearlyKwh,
        double reducedYearlyKwh,
        double originalDailyCost,
        double reducedDailyCost,
        double originalMonthlyCost,
        double reducedMonthlyCost,
        double originalYearlyCost,
        double reducedYearlyCost,
        double dailyKwhSaved,
        double monthlyKwhSaved,
        double yearlyKwhSaved,
        double dailyCostSaved,
        double monthlyCostSaved,
        double yearlyCostSaved,
        double reductionPercent
) {
}
