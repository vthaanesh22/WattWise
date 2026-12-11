package com.wattwise.model;

import java.util.List;

/**
 * Full response payload returned by {@code POST /api/advanced-analysis}.
 */
public record AdvancedAnalysisResult(
        double tariffPerKwh,
        HouseholdSummaryMetrics summary,
        List<ApplianceRankingEntry> applianceRankings,
        List<CategoryAnalysisSummary> categoryBreakdown,
        List<String> insights
) {
}
