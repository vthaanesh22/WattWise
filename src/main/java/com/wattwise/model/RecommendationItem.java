package com.wattwise.model;

/**
 * A single rule-based energy savings recommendation calculated from household appliance data.
 */
public record RecommendationItem(
        String ruleId,
        String severity,
        String title,
        String description,
        String applianceName,
        double currentHoursPerDay,
        double suggestedTargetHoursPerDay,
        double sharePercent,
        double monthlyKwhSaved,
        double yearlyKwhSaved,
        double monthlyCostSaved,
        double yearlyCostSaved
) {
}
