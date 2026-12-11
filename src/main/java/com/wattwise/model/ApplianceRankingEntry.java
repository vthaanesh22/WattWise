package com.wattwise.model;

/**
 * Ranked appliance energy consumption and percentage contribution entry.
 */
public record ApplianceRankingEntry(
        int rank,
        String applianceName,
        String category,
        double powerWatts,
        double hoursPerDay,
        double dailyKwh,
        double monthlyKwh,
        double yearlyKwh,
        double dailyCost,
        double monthlyCost,
        double yearlyCost,
        double sharePercent
) {
}
