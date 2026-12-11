package com.wattwise.http;

import com.wattwise.model.AdvancedAnalysisRequest;
import com.wattwise.model.AdvancedAnalysisResult;
import com.wattwise.service.AdvancedEnergyAnalysisService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/advanced-analysis} requests by delegating to
 * {@link AdvancedEnergyAnalysisService} and returning ranked appliances,
 * category breakdowns, household metrics, and insights.
 */
public class AdvancedAnalysisHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 64 * 1024;

    private final AdvancedEnergyAnalysisService analysisService;

    public AdvancedAnalysisHandler(AdvancedEnergyAnalysisService analysisService) {
        super(MAX_BODY_BYTES);
        this.analysisService = analysisService;
    }

    @Override
    protected String handlePost(String requestBody) {
        AdvancedAnalysisRequest request = JsonCodec.parseAdvancedAnalysisRequest(requestBody);
        AdvancedAnalysisResult result = analysisService.analyze(request);
        return JsonCodec.toJson(result);
    }
}
