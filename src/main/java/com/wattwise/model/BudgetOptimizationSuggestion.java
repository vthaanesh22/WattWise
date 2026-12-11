package com.wattwise.model;

/**
 * Rule-based, explainable cost-optimization suggestion derived from registered appliance data.
 */
public record BudgetOptimizationSuggestion(
        String ruleId,
        String applianceName,
        double currentHoursPerDay,
        double suggestedHoursPerDay,
        double currentMonthlyCost,
        double estimatedRevisedMonthlyCost,
        double potentialMonthlySavings,
        double potentialMonthlyKwhSaved,
        String suggestedChangeText,
        String explanation
) {
}
