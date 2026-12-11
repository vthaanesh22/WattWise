package com.wattwise.service;

import com.wattwise.model.AnalysisResult;
import com.wattwise.model.ApplianceItemRequest;
import com.wattwise.model.ApplianceRequest;
import com.wattwise.model.ApplianceScheduleRequest;
import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.model.SchedulePriority;
import com.wattwise.model.ScheduleResult;
import com.wattwise.model.ScheduledAppliance;
import com.wattwise.model.SchedulingRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Intelligent priority-based appliance scheduling and conflict-resolution engine.
 * <p>
 * Uses {@link PriorityQueue}, {@link Comparator}, {@link LocalTime}, and {@link Duration}
 * to allocate non-overlapping operating windows (when exclusive operation is enabled)
 * while reusing {@link EnergyCalculatorService} for all energy consumption and cost math.
 */
public class SchedulingService {

    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final int MAX_APPLIANCES = 100;
    private static final int MAX_CATEGORY_LENGTH = 40;
    private static final Pattern STRICT_TIME_PATTERN = Pattern.compile("^\\d{2}:\\d{2}$");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");

    private final EnergyCalculatorService calculatorService;

    public SchedulingService(EnergyCalculatorService calculatorService) {
        this.calculatorService = Objects.requireNonNull(
                calculatorService, "EnergyCalculatorService must not be null.");
    }

    /**
     * Validates scheduling preferences, resolves priority and time-window allocation,
     * detects impossible scheduling conflicts, and calculates scheduled energy and costs.
     *
     * @param request scheduling request payload with tariff, exclusivity, and appliance preferences
     * @return generated schedule timeline, conflict warnings, and energy/cost summary
     */
    public ScheduleResult generateSchedule(SchedulingRequest request) {
        if (request == null) {
            throw new SchedulingException("Scheduling request payload must not be null.");
        }

        List<ApplianceScheduleRequest> rawAppliances = request.appliances();
        if (rawAppliances == null || rawAppliances.isEmpty()) {
            throw new SchedulingException("At least one registered appliance is required to generate a schedule.");
        }
        if (rawAppliances.size() > MAX_APPLIANCES) {
            throw new SchedulingException("At most " + MAX_APPLIANCES + " appliances can be scheduled per request.");
        }

        List<ApplianceTask> tasks = validateAndPrepareTasks(request.tariffPerKwh(), rawAppliances);

        List<ApplianceTask> continuousTasks = new ArrayList<>();
        List<ApplianceTask> schedulableTasks = new ArrayList<>();
        for (ApplianceTask task : tasks) {
            if (task.continuous()) {
                continuousTasks.add(task);
            } else {
                schedulableTasks.add(task);
            }
        }

        if (request.exclusiveOperation()) {
            long totalRequiredMinutes = schedulableTasks.stream()
                    .mapToLong(ApplianceTask::durationMinutes)
                    .sum();
            if (totalRequiredMinutes > MINUTES_PER_DAY) {
                long excessMinutes = totalRequiredMinutes - MINUTES_PER_DAY;
                throw new SchedulingException(
                        "Exclusive scheduling cannot fit all non-continuous appliances into a single 24-hour day: "
                                + "combined duration is "
                                + formatDurationHours(Duration.ofMinutes(totalRequiredMinutes))
                                + " hrs across " + schedulableTasks.size()
                                + " appliance(s), exceeding the 24-hour daily capacity by "
                                + formatDurationHours(Duration.ofMinutes(excessMinutes))
                                + " hrs. Reduce appliance durations, mark always-on devices (such as refrigerators) "
                                + "as Always-On (24/7), or turn OFF Exclusive Operation to run appliances concurrently.");
            }
        }

        Comparator<ApplianceTask> taskComparator = Comparator
                .comparingInt((ApplianceTask t) -> t.priority().rank())
                .thenComparing(ApplianceTask::preferredStart)
                .thenComparing(ApplianceTask::applianceName, String.CASE_INSENSITIVE_ORDER);

        PriorityQueue<ApplianceTask> fixedQueue = new PriorityQueue<>(taskComparator);
        PriorityQueue<ApplianceTask> flexibleQueue = new PriorityQueue<>(taskComparator);
        for (ApplianceTask task : schedulableTasks) {
            if (task.fixedWindow()) {
                fixedQueue.add(task);
            } else {
                flexibleQueue.add(task);
            }
        }

        List<AllocatedSlot> occupiedSlots = new ArrayList<>();
        List<PlacedSchedule> placements = new ArrayList<>(tasks.size());
        List<String> conflictWarnings = new ArrayList<>();

        // Always-on / continuous appliances (e.g., refrigerators, routers) run 00:00–24:00
        // in the background and do not reserve exclusive time slots or block other appliances.
        for (ApplianceTask task : continuousTasks) {
            String note = request.exclusiveOperation()
                    ? "Always-on continuous appliance (runs 24/7 in background; excluded from exclusive conflicts)"
                    : "Always-on continuous appliance (runs 24/7 in background)";
            placements.add(new PlacedSchedule(task, true, 0, MINUTES_PER_DAY, false, note));
        }

        if (request.exclusiveOperation()) {
            // Fixed-window appliances cannot move outside their preferred time windows,
            // so allocate them first in priority + earliest-start order.
            while (!fixedQueue.isEmpty()) {
                ApplianceTask task = fixedQueue.poll();
                int slotStart = findEarliestFreeStart(
                        occupiedSlots, task.prefStartMin(), task.prefEndMin(), task.durationMinutes());
                if (slotStart < 0) {
                    String blockers = describeOverlaps(occupiedSlots, task.prefStartMin(), task.prefEndMin());
                    throw new SchedulingException(
                            "Scheduling conflict for fixed-time appliance '" + task.applianceName()
                                    + "' (" + task.priority().label() + " priority): requires "
                                    + formatDurationHours(task.requiredDuration()) + " hrs inside fixed window "
                                    + formatMinute(task.prefStartMin()) + "–" + formatMinute(task.prefEndMin())
                                    + ", which conflicts with " + blockers + ".");
                }
                int slotEnd = slotStart + task.durationMinutes();
                String note = "Fixed window";
                if (slotStart != task.prefStartMin()) {
                    String blockers = describeOverlaps(
                            occupiedSlots, task.prefStartMin(), slotStart + task.durationMinutes());
                    note = "Scheduled inside fixed window starting at " + formatMinute(slotStart)
                            + " (after " + blockers + ")";
                }
                AllocatedSlot allocated = new AllocatedSlot(task.applianceName(), task.priority(), slotStart, slotEnd);
                insertSorted(occupiedSlots, allocated);
                placements.add(new PlacedSchedule(task, true, slotStart, slotEnd, false, note));
            }

            // Flexible appliances claim slots next using the priority queue strictly
            // inside their configured preferred window. Never move outside the window;
            // mark as UNSCHEDULED with a clear conflict warning if no contiguous slot fits.
            while (!flexibleQueue.isEmpty()) {
                ApplianceTask task = flexibleQueue.poll();
                int slotStart = findEarliestFreeStart(
                        occupiedSlots, task.prefStartMin(), task.prefEndMin(), task.durationMinutes());

                if (slotStart >= 0) {
                    int slotEnd = slotStart + task.durationMinutes();
                    String note;
                    if (slotStart == task.prefStartMin()) {
                        note = "Scheduled at preferred time";
                    } else {
                        String blockers = describeOverlaps(
                                occupiedSlots, task.prefStartMin(), slotStart);
                        note = "Scheduled within preferred window (" + formatMinute(task.prefStartMin())
                                + "–" + formatMinute(task.prefEndMin()) + ") starting at "
                                + formatMinute(slotStart) + " (after " + blockers + ")";
                    }
                    AllocatedSlot allocated = new AllocatedSlot(task.applianceName(), task.priority(), slotStart, slotEnd);
                    insertSorted(occupiedSlots, allocated);
                    placements.add(new PlacedSchedule(task, true, slotStart, slotEnd, false, note));
                } else {
                    String blockers = describeOverlaps(occupiedSlots, task.prefStartMin(), task.prefEndMin());
                    int largestGapInWindow = largestAvailableGapInRange(
                            occupiedSlots, task.prefStartMin(), task.prefEndMin());
                    String requiredHrsText = formatDurationHours(task.requiredDuration());
                    String freeGapText = formatDurationHours(Duration.ofMinutes(largestGapInWindow));
                    String windowText = formatMinute(task.prefStartMin()) + "–" + formatMinute(task.prefEndMin());
                    String blockerText = blockers.isEmpty() ? "existing reservations" : blockers;

                    String note = "UNSCHEDULED: Requires " + requiredHrsText
                            + " hrs inside preferred window " + windowText
                            + ", conflicts with " + blockerText
                            + " (largest free slot in window: " + freeGapText + " hrs; "
                            + requiredHrsText + " hrs unscheduled)";
                    conflictWarnings.add(task.applianceName() + " (" + task.priority().label()
                            + " priority) was marked UNSCHEDULED: requires " + requiredHrsText
                            + " hrs inside preferred window " + windowText + ", which conflicts with "
                            + blockerText + " (largest remaining free slot in window: " + freeGapText
                            + " hrs; " + requiredHrsText + " hrs could not be scheduled).");
                    placements.add(new PlacedSchedule(task, false, -1, -1, false, note));
                }
            }
        } else {
            // Concurrent operation allowed: combine both queues in priority order
            // and place each appliance at its preferred start time.
            PriorityQueue<ApplianceTask> allQueue = new PriorityQueue<>(taskComparator);
            allQueue.addAll(fixedQueue);
            allQueue.addAll(flexibleQueue);

            while (!allQueue.isEmpty()) {
                ApplianceTask task = allQueue.poll();
                int slotStart = task.prefStartMin();
                int slotEnd = slotStart + task.durationMinutes();
                String overlapping = describeOverlaps(occupiedSlots, slotStart, slotEnd);
                String note = overlapping.isEmpty()
                        ? (task.fixedWindow() ? "Fixed window" : "Scheduled at preferred time")
                        : "Runs concurrently with " + overlapping;
                insertSorted(occupiedSlots,
                        new AllocatedSlot(task.applianceName(), task.priority(), slotStart, slotEnd));
                placements.add(new PlacedSchedule(task, true, slotStart, slotEnd, false, note));
            }
        }

        // Order output timeline chronologically by scheduled start time, then priority;
        // place any UNSCHEDULED items after scheduled slots ordered by priority.
        placements.sort(Comparator
                .comparing((PlacedSchedule p) -> !p.scheduled())
                .thenComparingInt(PlacedSchedule::startMinute)
                .thenComparingInt(p -> p.task().priority().rank())
                .thenComparing(p -> p.task().preferredStart())
                .thenComparing(p -> p.task().applianceName(), String.CASE_INSENSITIVE_ORDER));

        return buildScheduleResult(
                request.tariffPerKwh(),
                request.exclusiveOperation(),
                placements,
                conflictWarnings);
    }

    private List<ApplianceTask> validateAndPrepareTasks(
            double tariffPerKwh,
            List<ApplianceScheduleRequest> rawAppliances) {

        List<ApplianceTask> tasks = new ArrayList<>(rawAppliances.size());

        for (int i = 0; i < rawAppliances.size(); i++) {
            ApplianceScheduleRequest item = rawAppliances.get(i);
            if (item == null) {
                throw new SchedulingException("Appliance #" + (i + 1) + " must not be null.");
            }

            SchedulePriority priority;
            try {
                priority = SchedulePriority.fromString(item.priority());
            } catch (IllegalArgumentException ex) {
                throw new SchedulingException("Appliance #" + (i + 1) + ": " + ex.getMessage(), ex);
            }

            String category = normalizeCategory(item.category(), i);
            boolean continuous = item.continuous();
            LocalTime prefStart;
            int prefStartMin;
            int prefEndMin;
            Duration availableWindow;
            String windowFormatted;

            if (continuous) {
                prefStart = LocalTime.MIDNIGHT;
                prefStartMin = 0;
                prefEndMin = MINUTES_PER_DAY;
                availableWindow = Duration.ofHours(24);
                windowFormatted = "00:00–24:00";
            } else {
                prefStart = parseStartTime(item.preferredStartTime(), i);
                EndTimeSpec prefEnd = parseEndTime(item.preferredEndTime(), i);

                availableWindow = prefEnd.endOfDay()
                        ? Duration.between(prefStart, LocalTime.MAX).plusNanos(1)
                        : Duration.between(prefStart, prefEnd.time());

                if (availableWindow.isZero() || availableWindow.isNegative()) {
                    throw new SchedulingException(
                            "Appliance #" + (i + 1) + " (" + safeName(item.applianceName())
                                    + "): Preferred end time (" + prefEnd.formatted()
                                    + ") must be after preferred start time (" + formatTime(prefStart) + ").");
                }

                prefStartMin = prefStart.getHour() * 60 + prefStart.getMinute();
                prefEndMin = prefEnd.endOfDay()
                        ? MINUTES_PER_DAY
                        : prefEnd.time().getHour() * 60 + prefEnd.time().getMinute();
                windowFormatted = formatTime(prefStart) + "–" + prefEnd.formatted();
            }

            double reqHours = item.requiredDurationHours();
            if (!Double.isFinite(reqHours) || reqHours <= 0 || reqHours > 24.0) {
                throw new SchedulingException(
                        "Appliance #" + (i + 1) + " (" + safeName(item.applianceName())
                                + "): Required operating duration must be greater than 0 and at most 24 hours.");
            }

            long reqMinutesLong = Math.round(reqHours * 60.0);
            if (reqMinutesLong < 1) {
                throw new SchedulingException(
                        "Appliance #" + (i + 1) + " (" + safeName(item.applianceName())
                                + "): Required operating duration must be at least 1 minute.");
            }
            if (reqMinutesLong > MINUTES_PER_DAY) {
                reqMinutesLong = MINUTES_PER_DAY;
            }
            int durationMinutes = (int) reqMinutesLong;
            Duration requiredDuration = Duration.ofMinutes(durationMinutes);

            if (!continuous && requiredDuration.compareTo(availableWindow) > 0) {
                throw new SchedulingException(
                        "Appliance #" + (i + 1) + " (" + safeName(item.applianceName())
                                + "): Required duration (" + formatDurationHours(requiredDuration)
                                + " hrs) exceeds the " + (item.fixedWindow() ? "fixed" : "preferred")
                                + " window (" + windowFormatted + ", "
                                + formatDurationHours(availableWindow) + " hrs available).");
            }

            double durationHoursExact = BigDecimal.valueOf(durationMinutes)
                    .divide(BigDecimal.valueOf(60), 6, RoundingMode.HALF_UP)
                    .doubleValue();

            // Reuse EnergyCalculatorService for canonical name, powerWatts, tariff, and hours validation.
            AnalysisResult validatedSingle;
            try {
                validatedSingle = calculatorService.analyze(new ApplianceRequest(
                        item.applianceName(),
                        item.powerWatts(),
                        durationHoursExact,
                        tariffPerKwh));
            } catch (IllegalArgumentException ex) {
                throw new SchedulingException("Appliance #" + (i + 1) + ": " + ex.getMessage(), ex);
            }

            Double currentHours = item.currentHoursPerDay();
            if (currentHours != null) {
                if (!Double.isFinite(currentHours) || currentHours < 0 || currentHours > 24) {
                    throw new SchedulingException(
                            "Appliance #" + (i + 1) + " (" + validatedSingle.applianceName()
                                    + "): Existing daily usage must be between 0 and 24 hours.");
                }
            }

            tasks.add(new ApplianceTask(
                    validatedSingle.applianceName(),
                    category,
                    validatedSingle.powerWatts(),
                    currentHours,
                    priority,
                    prefStart,
                    prefStartMin,
                    prefEndMin,
                    requiredDuration,
                    durationMinutes,
                    durationHoursExact,
                    !continuous && item.fixedWindow(),
                    continuous));
        }

        return tasks;
    }

    private ScheduleResult buildScheduleResult(
            double tariffPerKwh,
            boolean exclusiveOperation,
            List<PlacedSchedule> placements,
            List<String> conflictWarnings) {

        List<ApplianceItemRequest> scheduledCalcItems = new ArrayList<>(placements.size());
        List<ApplianceItemRequest> baselineCalcItems = new ArrayList<>(placements.size());
        boolean hasBaseline = true;

        for (PlacedSchedule placement : placements) {
            ApplianceTask task = placement.task();
            scheduledCalcItems.add(new ApplianceItemRequest(
                    task.applianceName(),
                    task.powerWatts(),
                    placement.scheduled() ? task.durationHoursExact() : 0.0));
            if (task.currentHoursPerDay() != null) {
                baselineCalcItems.add(new ApplianceItemRequest(
                        task.applianceName(),
                        task.powerWatts(),
                        task.currentHoursPerDay()));
            } else {
                hasBaseline = false;
            }
        }

        // Reuse EnergyCalculatorService for all household energy & cost calculations.
        HouseholdAnalysisResult scheduledHousehold = calculatorService.analyzeHousehold(
                new HouseholdAnalysisRequest(tariffPerKwh, scheduledCalcItems));

        List<ScheduledAppliance> scheduledAppliances = new ArrayList<>(placements.size());
        int scheduledCount = 0;
        int unscheduledCount = 0;
        int continuousCount = 0;
        for (int i = 0; i < placements.size(); i++) {
            PlacedSchedule p = placements.get(i);
            ApplianceTask task = p.task();
            if (p.scheduled()) {
                scheduledCount++;
                if (task.continuous()) {
                    continuousCount++;
                }
            } else {
                unscheduledCount++;
            }
            AnalysisResult calc = scheduledHousehold.appliances().get(i);
            scheduledAppliances.add(new ScheduledAppliance(
                    calc.applianceName(),
                    task.category(),
                    task.priority().label(),
                    calc.powerWatts(),
                    p.scheduled() ? "SCHEDULED" : "UNSCHEDULED",
                    p.scheduled(),
                    p.scheduled() ? formatMinute(p.startMinute()) : "UNSCHEDULED",
                    p.scheduled() ? formatMinute(p.endMinute()) : "UNSCHEDULED",
                    calc.hoursPerDay(),
                    p.scheduled() ? 0.0 : task.durationHoursExact(),
                    formatMinute(task.prefStartMin()),
                    formatMinute(task.prefEndMin()),
                    task.fixedWindow(),
                    task.continuous(),
                    p.shiftedFromPreferred(),
                    p.conflictNote(),
                    calc.dailyKwh(),
                    calc.monthlyKwh(),
                    calc.dailyCost(),
                    calc.monthlyCost()));
        }

        double baselineDailyKwh = 0.0;
        double baselineMonthlyKwh = 0.0;
        double baselineDailyCost = 0.0;
        double baselineMonthlyCost = 0.0;
        double dailyKwhDiff = 0.0;
        double monthlyKwhDiff = 0.0;
        double dailyCostDiff = 0.0;
        double monthlyCostDiff = 0.0;

        if (hasBaseline && !baselineCalcItems.isEmpty()) {
            HouseholdAnalysisResult baseline = calculatorService.analyzeHousehold(
                    new HouseholdAnalysisRequest(tariffPerKwh, baselineCalcItems));
            baselineDailyKwh = baseline.totalDailyKwh();
            baselineMonthlyKwh = baseline.totalMonthlyKwh();
            baselineDailyCost = baseline.totalDailyCost();
            baselineMonthlyCost = baseline.totalMonthlyCost();

            dailyKwhDiff = roundDiff(baselineDailyKwh, scheduledHousehold.totalDailyKwh(), 3);
            monthlyKwhDiff = roundDiff(baselineMonthlyKwh, scheduledHousehold.totalMonthlyKwh(), 3);
            dailyCostDiff = roundDiff(baselineDailyCost, scheduledHousehold.totalDailyCost(), 2);
            monthlyCostDiff = roundDiff(baselineMonthlyCost, scheduledHousehold.totalMonthlyCost(), 2);
        }

        return new ScheduleResult(
                scheduledHousehold.tariffPerKwh(),
                exclusiveOperation,
                scheduledCount,
                unscheduledCount,
                continuousCount,
                scheduledHousehold.totalDailyKwh(),
                scheduledHousehold.totalMonthlyKwh(),
                scheduledHousehold.totalDailyCost(),
                scheduledHousehold.totalMonthlyCost(),
                hasBaseline,
                baselineDailyKwh,
                baselineMonthlyKwh,
                baselineDailyCost,
                baselineMonthlyCost,
                dailyKwhDiff,
                monthlyKwhDiff,
                dailyCostDiff,
                monthlyCostDiff,
                List.copyOf(conflictWarnings),
                List.copyOf(scheduledAppliances));
    }

    private static int findEarliestFreeStart(
            List<AllocatedSlot> occupiedSorted,
            int rangeStart,
            int rangeEnd,
            int durationMin) {
        if (rangeEnd - rangeStart < durationMin) {
            return -1;
        }
        int candidate = rangeStart;
        for (AllocatedSlot slot : occupiedSorted) {
            if (slot.endMinute() <= candidate) {
                continue;
            }
            if (slot.startMinute() >= candidate + durationMin) {
                return candidate + durationMin <= rangeEnd ? candidate : -1;
            }
            candidate = Math.max(candidate, slot.endMinute());
            if (candidate + durationMin > rangeEnd) {
                return -1;
            }
        }
        return candidate + durationMin <= rangeEnd ? candidate : -1;
    }

    private static int largestAvailableGapInRange(
            List<AllocatedSlot> occupiedSorted,
            int rangeStart,
            int rangeEnd) {
        int cursor = rangeStart;
        int maxGap = 0;
        for (AllocatedSlot slot : occupiedSorted) {
            if (slot.endMinute() <= rangeStart) {
                continue;
            }
            if (slot.startMinute() >= rangeEnd) {
                break;
            }
            if (slot.startMinute() > cursor) {
                maxGap = Math.max(maxGap, slot.startMinute() - cursor);
            }
            cursor = Math.max(cursor, Math.min(slot.endMinute(), rangeEnd));
        }
        maxGap = Math.max(maxGap, rangeEnd - cursor);
        return maxGap;
    }

    private static String describeOverlaps(List<AllocatedSlot> occupiedSorted, int startMin, int endMin) {
        return occupiedSorted.stream()
                .filter(slot -> slot.startMinute() < endMin && slot.endMinute() > startMin)
                .map(slot -> slot.applianceName() + " (" + formatMinute(slot.startMinute())
                        + "–" + formatMinute(slot.endMinute()) + ")")
                .collect(Collectors.joining(", "));
    }

    private static void insertSorted(List<AllocatedSlot> occupiedSorted, AllocatedSlot slot) {
        occupiedSorted.add(slot);
        occupiedSorted.sort(Comparator
                .comparingInt(AllocatedSlot::startMinute)
                .thenComparingInt(AllocatedSlot::endMinute));
    }

    private static LocalTime parseStartTime(String raw, int index) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!STRICT_TIME_PATTERN.matcher(trimmed).matches()) {
            throw new SchedulingException(
                    "Appliance #" + (index + 1) + ": Preferred start time '" + raw
                            + "' must use HH:mm format (00:00 to 23:59).");
        }
        try {
            return LocalTime.parse(trimmed, TIME_FORMATTER);
        } catch (DateTimeParseException ex) {
            throw new SchedulingException(
                    "Appliance #" + (index + 1) + ": Invalid preferred start time '" + raw + "'.", ex);
        }
    }

    private static EndTimeSpec parseEndTime(String raw, int index) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!STRICT_TIME_PATTERN.matcher(trimmed).matches()) {
            throw new SchedulingException(
                    "Appliance #" + (index + 1) + ": Preferred end time '" + raw
                            + "' must use HH:mm format (00:01 to 24:00).");
        }
        if ("24:00".equals(trimmed)) {
            return new EndTimeSpec(null, true);
        }
        try {
            return new EndTimeSpec(LocalTime.parse(trimmed, TIME_FORMATTER), false);
        } catch (DateTimeParseException ex) {
            throw new SchedulingException(
                    "Appliance #" + (index + 1) + ": Invalid preferred end time '" + raw + "'.", ex);
        }
    }

    private static String normalizeCategory(String rawCategory, int index) {
        if (rawCategory == null || rawCategory.isBlank()) {
            return "Other";
        }
        String trimmed = rawCategory.trim();
        if (trimmed.length() > MAX_CATEGORY_LENGTH) {
            throw new SchedulingException(
                    "Appliance #" + (index + 1) + ": Category must be " + MAX_CATEGORY_LENGTH + " characters or fewer.");
        }
        return trimmed;
    }

    private static String safeName(String rawName) {
        return rawName == null || rawName.isBlank() ? "Unnamed Appliance" : rawName.trim();
    }

    private static String formatTime(LocalTime time) {
        return time.format(TIME_FORMATTER);
    }

    private static String formatMinute(int minuteOfDay) {
        if (minuteOfDay >= MINUTES_PER_DAY) {
            return "24:00";
        }
        return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(TIME_FORMATTER);
    }

    private static String formatDurationHours(Duration duration) {
        return BigDecimal.valueOf(duration.toMinutes())
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)
                .stripTrailingZeros()
                .toPlainString();
    }

    private static double roundDiff(double baseline, double scheduled, int scale) {
        return BigDecimal.valueOf(baseline)
                .subtract(BigDecimal.valueOf(scheduled))
                .setScale(scale, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private record EndTimeSpec(LocalTime time, boolean endOfDay) {
        String formatted() {
            return endOfDay ? "24:00" : time.format(TIME_FORMATTER);
        }
    }

    private record ApplianceTask(
            String applianceName,
            String category,
            double powerWatts,
            Double currentHoursPerDay,
            SchedulePriority priority,
            LocalTime preferredStart,
            int prefStartMin,
            int prefEndMin,
            Duration requiredDuration,
            int durationMinutes,
            double durationHoursExact,
            boolean fixedWindow,
            boolean continuous
    ) {
    }

    private record AllocatedSlot(
            String applianceName,
            SchedulePriority priority,
            int startMinute,
            int endMinute
    ) {
    }

    private record PlacedSchedule(
            ApplianceTask task,
            boolean scheduled,
            int startMinute,
            int endMinute,
            boolean shiftedFromPreferred,
            String conflictNote
    ) {
    }
}
