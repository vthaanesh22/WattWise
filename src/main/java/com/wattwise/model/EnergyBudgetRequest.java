package com.wattwise.model;

import java.util.List;

/**
 * Input payload submitted to {@code POST /api/budget/analyze}.
 */
public record EnergyBudgetRequest(
        double monthlyBudget,
        double tariffPerKwh,
        String budgetMonth,
        String calculationMode,
        List<CategorizedApplianceRequest> appliances
) {
}
