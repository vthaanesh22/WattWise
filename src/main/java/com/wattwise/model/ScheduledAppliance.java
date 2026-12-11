package com.wattwise.model;

/**
 * Scheduled daily time slot, energy consumption, cost, and conflict note for one appliance.
 */
public record ScheduledAppliance(
        String applianceName,
        String category,
        String priority,
        double powerWatts,
        String status,
        boolean scheduled,
        String startTime,
        String endTime,
        double durationHours,
        double unscheduledDurationHours,
        String preferredStartTime,
        String preferredEndTime,
        boolean fixedWindow,
        boolean continuous,
        boolean shiftedFromPreferred,
        String conflictNote,
        double dailyKwh,
        double monthlyKwh,
        double dailyCost,
        double monthlyCost
) {
}
