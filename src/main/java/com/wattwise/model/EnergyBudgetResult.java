package com.wattwise.model;

import java.util.List;

/**
 * Complete monthly energy budget analysis, calendar-aware expense forecast,
 * alert status, appliance cost breakdown, and optimization suggestions
 * returned by {@code POST /api/budget/analyze}.
 */
public record EnergyBudgetResult(
        double monthlyBudget,
        double tariffPerKwh,
        String budgetMonth,
        String budgetMonthLabel,
        int daysInMonth,
        String calculationMode,
        String calculationBasisLabel,
        String forecastBasisLabel,
        double estimatedDailyKwh,
        double estimatedMonthlyKwh,
        double estimatedDailyCost,
        double estimatedMonthlyCost,
        double budgetRemaining,
        double utilizationPercent,
        double projectedMonthlyKwh,
        double projectedMonthlyCost,
        double projectedRemainingBudget,
        double potentialOverspendingAmount,
        double projectedUtilizationPercent,
        String projectedStatusCode,
        String projectedStatusTitle,
        String forecastNote,
        BudgetAlert alert,
        List<BudgetApplianceBreakdown> applianceBreakdown,
        List<BudgetOptimizationSuggestion> optimizationSuggestions
) {
}
