package com.wattwise.model;

/**
 * Appliance-level energy and cost contribution entry sorted by descending monthly cost.
 */
public record BudgetApplianceBreakdown(
        int rank,
        String applianceName,
        String category,
        double powerWatts,
        double hoursPerDay,
        double dailyKwh,
        double monthlyKwh,
        double dailyCost,
        double monthlyCost,
        double costContributionPercent,
        boolean highestCost
) {
}
