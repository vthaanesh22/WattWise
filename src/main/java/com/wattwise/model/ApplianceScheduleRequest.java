package com.wattwise.model;

/**
 * Scheduling preference and electrical configuration for a single household appliance.
 */
public record ApplianceScheduleRequest(
        String applianceName,
        String category,
        double powerWatts,
        Double currentHoursPerDay,
        String priority,
        String preferredStartTime,
        String preferredEndTime,
        double requiredDurationHours,
        boolean fixedWindow,
        boolean continuous
) {
    public ApplianceScheduleRequest(
            String applianceName,
            String category,
            double powerWatts,
            Double currentHoursPerDay,
            String priority,
            String preferredStartTime,
            String preferredEndTime,
            double requiredDurationHours,
            boolean fixedWindow) {
        this(applianceName, category, powerWatts, currentHoursPerDay, priority,
                preferredStartTime, preferredEndTime, requiredDurationHours, fixedWindow, false);
    }
}
