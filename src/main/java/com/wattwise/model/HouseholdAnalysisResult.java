package com.wattwise.model;

import java.util.List;

/**
 * Aggregated household electricity consumption and cost breakdown returned by
 * {@code POST /api/analyze-household}.
 */
public record HouseholdAnalysisResult(
        double tariffPerKwh,
        List<AnalysisResult> appliances,
        double totalDailyKwh,
        double totalMonthlyKwh,
        double totalYearlyKwh,
        double totalDailyCost,
        double totalMonthlyCost,
        double totalYearlyCost
) {
}
