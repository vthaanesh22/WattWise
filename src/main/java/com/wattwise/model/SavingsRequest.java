package com.wattwise.model;

/**
 * Input payload submitted to {@code POST /api/savings}.
 */
public record SavingsRequest(
        String applianceName,
        double powerWatts,
        double currentHoursPerDay,
        double targetHoursPerDay,
        double tariffPerKwh
) {
}
