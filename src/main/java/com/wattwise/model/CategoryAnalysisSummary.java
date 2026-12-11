package com.wattwise.model;

/**
 * Aggregated consumption, cost, and share percentage for an appliance category.
 */
public record CategoryAnalysisSummary(
        String category,
        int applianceCount,
        double dailyKwh,
        double monthlyKwh,
        double yearlyKwh,
        double monthlyCost,
        double yearlyCost,
        double sharePercent
) {
}
