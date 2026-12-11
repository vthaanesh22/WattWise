package com.wattwise.model;

import java.util.List;

/**
 * Input payload submitted to {@code POST /api/schedule}.
 */
public record SchedulingRequest(
        double tariffPerKwh,
        boolean exclusiveOperation,
        List<ApplianceScheduleRequest> appliances
) {
}
