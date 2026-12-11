package com.wattwise.model;

/**
 * Aggregated household metrics including averages, top consumer, and top-three share.
 */
public record HouseholdSummaryMetrics(
        int applianceCount,
        double totalDailyKwh,
        double totalMonthlyKwh,
        double totalYearlyKwh,
        double totalDailyCost,
        double totalMonthlyCost,
        double totalYearlyCost,
        double averageDailyKwhPerAppliance,
        double averageMonthlyKwhPerAppliance,
        double averageMonthlyCostPerAppliance,
        String highestConsumingAppliance,
        double highestConsumingSharePercent,
        int topNCount,
        double topThreeMonthlyKwh,
        double topThreeSharePercent
) {
}
