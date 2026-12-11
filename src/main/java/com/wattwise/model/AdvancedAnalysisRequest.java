package com.wattwise.model;

import java.util.List;

/**
 * Input payload submitted to {@code POST /api/advanced-analysis}.
 */
public record AdvancedAnalysisRequest(
        double tariffPerKwh,
        List<CategorizedApplianceRequest> appliances
) {
}
