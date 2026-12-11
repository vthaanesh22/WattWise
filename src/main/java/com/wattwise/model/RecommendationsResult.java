package com.wattwise.model;

import java.util.List;

/**
 * Aggregated rule-based household recommendations returned by {@code POST /api/recommendations}.
 */
public record RecommendationsResult(
        double tariffPerKwh,
        String highestConsumerName,
        double highestConsumerSharePercent,
        double totalPotentialMonthlyKwhSaved,
        double totalPotentialMonthlyCostSaved,
        List<RecommendationItem> recommendations
) {
}
