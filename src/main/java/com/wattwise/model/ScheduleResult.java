package com.wattwise.model;

import java.util.List;

/**
 * Complete intelligent scheduling output returned by {@code POST /api/schedule}.
 */
public record ScheduleResult(
        double tariffPerKwh,
        boolean exclusiveOperation,
        int scheduledCount,
        int unscheduledCount,
        int continuousCount,
        double totalScheduledDailyKwh,
        double totalScheduledMonthlyKwh,
        double totalScheduledDailyCost,
        double totalScheduledMonthlyCost,
        boolean hasBaselineComparison,
        double baselineDailyKwh,
        double baselineMonthlyKwh,
        double baselineDailyCost,
        double baselineMonthlyCost,
        double dailyKwhDifference,
        double monthlyKwhDifference,
        double dailyCostDifference,
        double monthlyCostDifference,
        List<String> conflictWarnings,
        List<ScheduledAppliance> scheduledAppliances
) {
}
