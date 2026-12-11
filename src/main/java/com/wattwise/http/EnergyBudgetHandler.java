package com.wattwise.http;

import com.wattwise.model.EnergyBudgetRequest;
import com.wattwise.model.EnergyBudgetResult;
import com.wattwise.service.EnergyBudgetService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/budget/analyze} requests for monthly electricity
 * budget utilization, calendar-aware forecasting, alerts, and cost optimization.
 */
public class EnergyBudgetHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final EnergyBudgetService budgetService;

    public EnergyBudgetHandler(EnergyBudgetService budgetService) {
        super(MAX_BODY_BYTES);
        this.budgetService = budgetService;
    }

    @Override
    protected String handlePost(String requestBody) {
        EnergyBudgetRequest request = JsonCodec.parseEnergyBudgetRequest(requestBody);
        EnergyBudgetResult result = budgetService.analyzeBudget(request);
        return JsonCodec.toJson(result);
    }
}
