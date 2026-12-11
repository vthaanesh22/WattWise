package com.wattwise.model;

/**
 * Electricity consumption and cost calculation returned by {@code POST /api/analyze}.
 */
public record AnalysisResult(
        String applianceName,
        double powerWatts,
        double hoursPerDay,
        double tariffPerKwh,
        double dailyKwh,
        double monthlyKwh,
        double yearlyKwh,
        double dailyCost,
        double monthlyCost,
        double yearlyCost
) {
}
