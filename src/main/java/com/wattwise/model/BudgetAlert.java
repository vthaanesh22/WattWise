package com.wattwise.model;

/**
 * Rule-based monthly electricity budget alert emitted by {@code EnergyBudgetService}.
 */
public record BudgetAlert(
        String statusCode,
        String severity,
        String title,
        double utilizationPercent,
        double estimatedMonthlyCost,
        double remainingAmount,
        double exceededAmount,
        String recommendedAction
) {
}
