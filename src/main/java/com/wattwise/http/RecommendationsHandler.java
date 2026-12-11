package com.wattwise.http;

import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.RecommendationsResult;
import com.wattwise.service.EnergyCalculatorService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/recommendations} requests by running deterministic
 * rule-based recommendation analysis in Java.
 */
public class RecommendationsHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final EnergyCalculatorService calculatorService;

    public RecommendationsHandler(EnergyCalculatorService calculatorService) {
        super(MAX_BODY_BYTES);
        this.calculatorService = calculatorService;
    }

    @Override
    protected String handlePost(String requestBody) {
        HouseholdAnalysisRequest request = JsonCodec.parseHouseholdAnalysisRequest(requestBody);
        RecommendationsResult result = calculatorService.generateRecommendations(request);
        return JsonCodec.toJson(result);
    }
}
