package com.wattwise.model;

/**
 * Input payload submitted to {@code POST /api/analyze}.
 */
public record ApplianceRequest(
        String applianceName,
        double powerWatts,
        double hoursPerDay,
        double tariffPerKwh
) {
}
