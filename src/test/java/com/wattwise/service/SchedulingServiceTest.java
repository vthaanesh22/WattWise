package com.wattwise.service;

import com.wattwise.model.ApplianceScheduleRequest;
import com.wattwise.model.ScheduleResult;
import com.wattwise.model.ScheduledAppliance;
import com.wattwise.model.SchedulingRequest;
import com.wattwise.util.JsonCodec;

import java.util.List;

/**
 * Dependency-free unit tests for {@link SchedulingService} and {@link JsonCodec}
 * covering preferred-window enforcement, priority order, fixed-window conflicts,
 * Always-On continuous appliances, insufficient slots, and concurrent scheduling.
 */
public final class SchedulingServiceTest {

    private final SchedulingService service = new SchedulingService(new EnergyCalculatorService());

    public static void main(String[] args) {
        SchedulingServiceTest suite = new SchedulingServiceTest();
        suite.testPreferredWindowNeverViolatedMarksUnscheduled();
        suite.testPriorityOrderHighMediumLowAndPreferredStartTieBreaker();
        suite.testFixedWindowReservationAndConflictException();
        suite.testInsufficientSlotsAndExclusive24HourCapacity();
        suite.testWindowAndDurationValidation();
        suite.testConcurrentSchedulingPreservedWithContinuous();
        suite.testJsonCodecDefaultsAndSerialization();
        System.out.println("ALL 7 SchedulingServiceTest suites PASSED.");
    }

    private void testPreferredWindowNeverViolatedMarksUnscheduled() {
        SchedulingRequest request = new SchedulingRequest(
                7.5,
                true,
                List.of(
                        new ApplianceScheduleRequest(
                                "Refrigerator", "Kitchen", 200, 24.0,
                                "HIGH", "00:00", "24:00", 24.0, false, true),
                        new ApplianceScheduleRequest(
                                "Air Conditioner", "Cooling", 1500, 8.0,
                                "HIGH", "14:00", "23:00", 6.0, false, false),
                        new ApplianceScheduleRequest(
                                "Ceiling Fan", "Cooling", 75, 10.0,
                                "MEDIUM", "12:00", "23:00", 6.0, false, false)
                ));

        ScheduleResult result = service.generateSchedule(request);
        assertEquals(2, result.scheduledCount(), "Refrigerator and AC should be scheduled");
        assertEquals(1, result.unscheduledCount(), "Ceiling Fan should be UNSCHEDULED");
        assertEquals(1, result.continuousCount(), "Refrigerator should be counted as continuous");

        ScheduledAppliance fridge = findByName(result, "Refrigerator");
        assertTrue(fridge.scheduled(), "Refrigerator must be scheduled");
        assertTrue(fridge.continuous(), "Refrigerator must be continuous");
        assertEquals("00:00", fridge.startTime(), "Refrigerator start");
        assertEquals("24:00", fridge.endTime(), "Refrigerator end");

        ScheduledAppliance ac = findByName(result, "Air Conditioner");
        assertTrue(ac.scheduled(), "AC must be scheduled");
        assertEquals("14:00", ac.startTime(), "AC start");
        assertEquals("20:00", ac.endTime(), "AC end");

        ScheduledAppliance fan = findByName(result, "Ceiling Fan");
        assertEquals("UNSCHEDULED", fan.status(), "Fan status must be UNSCHEDULED");
        assertTrue(!fan.scheduled(), "Fan scheduled flag must be false");
        assertEquals("UNSCHEDULED", fan.startTime(), "Fan must not get 00:00 slot");
        assertEquals("UNSCHEDULED", fan.endTime(), "Fan must not get 06:00 slot");
        assertClose(0.0, fan.durationHours(), "Unscheduled fan durationHours must be 0");
        assertClose(6.0, fan.unscheduledDurationHours(), "Unscheduled fan missing duration must be 6.0");
        assertClose(0.0, fan.dailyKwh(), "Unscheduled fan energy must be 0");
        assertTrue(fan.conflictNote().contains("12:00–23:00"), "Conflict note should mention preferred window");
        assertTrue(fan.conflictNote().contains("Air Conditioner"), "Conflict note should mention blocker");
        assertTrue(fan.conflictNote().contains("6"), "Conflict note should mention unscheduled duration");
        assertEquals(1, result.conflictWarnings().size(), "Should emit 1 conflict warning");
        assertClose(13.8, result.totalScheduledDailyKwh(), "Total daily kWh = 4.8 (fridge) + 9.0 (AC)");
        assertClose(103.5, result.totalScheduledDailyCost(), "Total daily cost = 13.8 * 7.5");
    }

    private void testPriorityOrderHighMediumLowAndPreferredStartTieBreaker() {
        SchedulingRequest request = new SchedulingRequest(
                7.5,
                true,
                List.of(
                        new ApplianceScheduleRequest(
                                "Dishwasher", "Kitchen", 1800, 2.0,
                                "LOW", "10:00", "15:00", 2.0, false, false),
                        new ApplianceScheduleRequest(
                                "Washing Machine", "Other", 1200, 2.0,
                                "MEDIUM", "10:00", "14:00", 2.0, false, false),
                        new ApplianceScheduleRequest(
                                "Geyser", "Other", 2000, 2.0,
                                "HIGH", "10:00", "12:00", 2.0, false, false)
                ));

        ScheduleResult result = service.generateSchedule(request);
        assertEquals(2, result.scheduledCount(), "High and Medium should be scheduled");
        assertEquals(1, result.unscheduledCount(), "Low should be UNSCHEDULED due to 1h remaining");

        ScheduledAppliance geyser = findByName(result, "Geyser");
        assertEquals("10:00", geyser.startTime(), "HIGH priority gets earliest preferred slot");
        assertEquals("12:00", geyser.endTime(), "HIGH priority ends 12:00");

        ScheduledAppliance washer = findByName(result, "Washing Machine");
        assertEquals("12:00", washer.startTime(), "MEDIUM priority shifts within its 10:00-14:00 window");
        assertEquals("14:00", washer.endTime(), "MEDIUM priority ends 14:00");

        ScheduledAppliance dishwasher = findByName(result, "Dishwasher");
        assertEquals("UNSCHEDULED", dishwasher.status(), "LOW priority cannot fit 2h in 14:00-15:00");
        assertClose(2.0, dishwasher.unscheduledDurationHours(), "2h unscheduled for Dishwasher");
    }

    private void testFixedWindowReservationAndConflictException() {
        // Fixed window reserves 14:00-16:00 first; flexible HIGH inside 13:00-18:00 fits at 16:00-18:00.
        SchedulingRequest okRequest = new SchedulingRequest(
                7.5,
                true,
                List.of(
                        new ApplianceScheduleRequest(
                                "Fixed Oven", "Kitchen", 2000, 2.0,
                                "MEDIUM", "14:00", "16:00", 2.0, true, false),
                        new ApplianceScheduleRequest(
                                "Flexible AC", "Cooling", 1500, 2.0,
                                "HIGH", "13:00", "18:00", 2.0, false, false)
                ));

        ScheduleResult okResult = service.generateSchedule(okRequest);
        assertEquals(2, okResult.scheduledCount(), "Both fixed and flexible inside 13:00-18:00 should fit");
        ScheduledAppliance fixedOven = findByName(okResult, "Fixed Oven");
        assertEquals("14:00", fixedOven.startTime(), "Fixed oven stays 14:00-16:00");
        ScheduledAppliance flexAc = findByName(okResult, "Flexible AC");
        assertEquals("16:00", flexAc.startTime(), "Flexible AC fits inside remaining 16:00-18:00 of its window");
        assertEquals("18:00", flexAc.endTime(), "Flexible AC ends 18:00");

        // Overlapping fixed windows must throw SchedulingException.
        SchedulingRequest conflictRequest = new SchedulingRequest(
                7.5,
                true,
                List.of(
                        new ApplianceScheduleRequest(
                                "AC", "Cooling", 1500, 2.0,
                                "HIGH", "18:00", "20:00", 2.0, true, false),
                        new ApplianceScheduleRequest(
                                "Heater", "Other", 2000, 2.0,
                                "MEDIUM", "19:00", "21:00", 2.0, true, false)
                ));
        assertThrows(SchedulingException.class, () -> service.generateSchedule(conflictRequest),
                "Overlapping fixed-window appliances must throw SchedulingException");
    }

    private void testInsufficientSlotsAndExclusive24HourCapacity() {
        // Total non-continuous > 24h (with continuous 24h Refrigerator excluded from limit) must throw.
        SchedulingRequest over24h = new SchedulingRequest(
                7.5,
                true,
                List.of(
                        new ApplianceScheduleRequest(
                                "Refrigerator", "Kitchen", 200, 24.0,
                                "HIGH", "00:00", "24:00", 24.0, false, true),
                        new ApplianceScheduleRequest(
                                "AC 1", "Cooling", 1500, 15.0,
                                "HIGH", "00:00", "24:00", 15.0, false, false),
                        new ApplianceScheduleRequest(
                                "AC 2", "Cooling", 1500, 10.0,
                                "MEDIUM", "00:00", "24:00", 10.0, false, false)
                ));
        SchedulingException ex = assertThrows(
                SchedulingException.class,
                () -> service.generateSchedule(over24h),
                "Total non-continuous duration > 24h must throw SchedulingException");
        assertTrue(ex.getMessage().contains("25 hrs"), "Error should explain 25 hrs total");
        assertTrue(ex.getMessage().contains("1 hrs"), "Error should explain 1 hr excess");

        // Insufficient contiguous gap inside preferred window (fragmented by higher-priority slots).
        SchedulingRequest fragmented = new SchedulingRequest(
                7.5,
                true,
                List.of(
                        new ApplianceScheduleRequest(
                                "Morning Slot", "Other", 1000, 3.0,
                                "HIGH", "10:00", "13:00", 3.0, true, false),
                        new ApplianceScheduleRequest(
                                "Evening Slot", "Other", 1000, 3.0,
                                "HIGH", "15:00", "18:00", 3.0, true, false),
                        new ApplianceScheduleRequest(
                                "Long Task", "Other", 1000, 4.0,
                                "LOW", "09:00", "19:00", 4.0, false, false)
                ));
        ScheduleResult fragResult = service.generateSchedule(fragmented);
        ScheduledAppliance longTask = findByName(fragResult, "Long Task");
        assertEquals("UNSCHEDULED", longTask.status(), "Fragmented 1h/2h/1h gaps cannot fit 4h task");
        assertTrue(longTask.conflictNote().contains("2 hrs"), "Should report largest free gap of 2 hrs");
    }

    private void testWindowAndDurationValidation() {
        SchedulingRequest endBeforeStart = new SchedulingRequest(
                7.5,
                false,
                List.of(new ApplianceScheduleRequest(
                        "AC", "Cooling", 1500, 2.0,
                        "HIGH", "20:00", "18:00", 2.0, false, false)));
        assertThrows(SchedulingException.class, () -> service.generateSchedule(endBeforeStart),
                "End time before start time must throw");

        SchedulingRequest durationExceedsWindow = new SchedulingRequest(
                7.5,
                false,
                List.of(new ApplianceScheduleRequest(
                        "Washer", "Other", 1200, 3.0,
                        "MEDIUM", "08:00", "10:00", 3.0, false, false)));
        assertThrows(SchedulingException.class, () -> service.generateSchedule(durationExceedsWindow),
                "Duration exceeding preferred window must throw");
    }

    private void testConcurrentSchedulingPreservedWithContinuous() {
        SchedulingRequest concurrent = new SchedulingRequest(
                7.5,
                false,
                List.of(
                        new ApplianceScheduleRequest(
                                "Refrigerator", "Kitchen", 200, 24.0,
                                "HIGH", "00:00", "24:00", 24.0, false, true),
                        new ApplianceScheduleRequest(
                                "Air Conditioner", "Cooling", 1500, 8.0,
                                "HIGH", "14:00", "23:00", 6.0, false, false),
                        new ApplianceScheduleRequest(
                                "Ceiling Fan", "Cooling", 75, 10.0,
                                "MEDIUM", "12:00", "23:00", 6.0, false, false)
                ));

        ScheduleResult result = service.generateSchedule(concurrent);
        assertTrue(!result.exclusiveOperation(), "Concurrent mode flag must be false");
        assertEquals(3, result.scheduledCount(), "All 3 appliances must be scheduled concurrently");
        assertEquals(0, result.unscheduledCount(), "None unscheduled in concurrent mode");

        ScheduledAppliance fan = findByName(result, "Ceiling Fan");
        assertEquals("12:00", fan.startTime(), "Fan starts at preferred 12:00 in concurrent mode");
        assertEquals("18:00", fan.endTime(), "Fan ends at 18:00 in concurrent mode");
        assertClose(0.45, fan.dailyKwh(), "Fan daily kWh = 75W * 6h / 1000 = 0.45");
        assertClose(14.25, result.totalScheduledDailyKwh(), "Total daily kWh = 4.8 + 9.0 + 0.45");
    }

    private void testJsonCodecDefaultsAndSerialization() {
        String omittedExclusiveJson = "{\"tariffPerKwh\":7.5,\"appliances\":[{\"applianceName\":\"Fan\",\"powerWatts\":75,\"priority\":\"MEDIUM\",\"preferredStartTime\":\"12:00\",\"preferredEndTime\":\"23:00\",\"requiredDurationHours\":6}]}";
        SchedulingRequest parsed = JsonCodec.parseSchedulingRequest(omittedExclusiveJson);
        assertTrue(!parsed.exclusiveOperation(), "exclusiveOperation must default to false");
        assertTrue(!parsed.appliances().get(0).continuous(), "continuous must default to false");

        ScheduleResult res = service.generateSchedule(parsed);
        String outJson = JsonCodec.toJson(res);
        assertTrue(outJson.contains("\"unscheduledCount\":0"), "Serialized JSON includes unscheduledCount");
        assertTrue(outJson.contains("\"status\":\"SCHEDULED\""), "Serialized JSON includes status");
    }

    private static ScheduledAppliance findByName(ScheduleResult result, String name) {
        return result.scheduledAppliances().stream()
                .filter(a -> name.equals(a.applianceName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing appliance in result: " + name));
    }

    private static void assertTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Assertion failed: " + message);
        }
    }

    private static void assertEquals(Object expected, Object actual, String message) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Assertion failed (" + message + "): expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertClose(double expected, double actual, String message) {
        if (Math.abs(expected - actual) > 1e-6) {
            throw new AssertionError("Assertion failed (" + message + "): expected=" + expected + ", actual=" + actual);
        }
    }

    private static <T extends Throwable> T assertThrows(Class<T> type, Runnable action, String message) {
        try {
            action.run();
        } catch (Throwable t) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
            throw new AssertionError("Expected " + type.getSimpleName() + " (" + message + "), got " + t, t);
        }
        throw new AssertionError("Expected " + type.getSimpleName() + " to be thrown: " + message);
    }
}
