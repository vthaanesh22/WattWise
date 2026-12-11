package com.wattwise.http;

import com.wattwise.model.SavingsRequest;
import com.wattwise.model.SavingsResult;
import com.wattwise.service.EnergyCalculatorService;
import com.wattwise.util.JsonCodec;

/**
 * Handles {@code POST /api/savings} requests for simulating reduced daily
 * appliance usage and computing energy and monetary savings.
 */
public class SavingsHandler extends AbstractJsonPostHandler {

    private static final int MAX_BODY_BYTES = 16 * 1024;

    private final EnergyCalculatorService calculatorService;

    public SavingsHandler(EnergyCalculatorService calculatorService) {
        super(MAX_BODY_BYTES);
        this.calculatorService = calculatorService;
    }

    @Override
    protected String handlePost(String requestBody) {
        SavingsRequest request = JsonCodec.parseSavingsRequest(requestBody);
        SavingsResult result = calculatorService.simulateSavings(request);
        return JsonCodec.toJson(result);
    }
}
