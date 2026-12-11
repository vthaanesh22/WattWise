package com.wattwise.http;

import com.wattwise.model.AnalysisResult;
import com.wattwise.model.ApplianceRequest;
import com.wattwise.service.EnergyCalculatorService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/analyze} requests for single-appliance calculations.
 */
public class AnalyzeHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 16 * 1024;

    private final EnergyCalculatorService calculatorService;

    public AnalyzeHandler(EnergyCalculatorService calculatorService) {
        super(MAX_BODY_BYTES);
        this.calculatorService = calculatorService;
    }

    @Override
    protected String handlePost(String requestBody) {
        ApplianceRequest request = JsonCodec.parseApplianceRequest(requestBody);
        AnalysisResult result = calculatorService.analyze(request);
        return JsonCodec.toJson(result);
    }
}
