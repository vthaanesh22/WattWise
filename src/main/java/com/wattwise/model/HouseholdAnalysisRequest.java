package com.wattwise.model;

import java.util.List;

/**
 * Input payload submitted to {@code POST /api/analyze-household}.
 */
public record HouseholdAnalysisRequest(
        double tariffPerKwh,
        List<ApplianceItemRequest> appliances
) {
}
