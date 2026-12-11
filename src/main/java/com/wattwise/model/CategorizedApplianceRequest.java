package com.wattwise.model;

/**
 * Represents a household appliance with its category for advanced energy analysis.
 */
public record CategorizedApplianceRequest(
        String applianceName,
        String category,
        double powerWatts,
        double hoursPerDay
) {
}
