package com.wattwise.model;

/**
 * Represents a single appliance entry within a household multi-appliance request.
 */
public record ApplianceItemRequest(
        String applianceName,
        double powerWatts,
        double hoursPerDay
) {
}
