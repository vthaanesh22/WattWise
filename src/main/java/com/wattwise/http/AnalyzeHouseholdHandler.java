package com.wattwise.http;

import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.service.EnergyCalculatorService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/analyze-household} requests for multi-appliance
 * household energy consumption and cost calculations.
 */
public class AnalyzeHouseholdHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final EnergyCalculatorService calculatorService;

    public AnalyzeHouseholdHandler(EnergyCalculatorService calculatorService) {
        super(MAX_BODY_BYTES);
        this.calculatorService = calculatorService;
    }

    @Override
    protected String handlePost(String requestBody) {
        HouseholdAnalysisRequest request = JsonCodec.parseHouseholdAnalysisRequest(requestBody);
        HouseholdAnalysisResult result = calculatorService.analyzeHousehold(request);
        return JsonCodec.toJson(result);
    }
}
