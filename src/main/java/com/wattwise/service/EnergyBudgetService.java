package com.wattwise.service;

import com.wattwise.model.AnalysisResult;
import com.wattwise.model.ApplianceItemRequest;
import com.wattwise.model.BudgetAlert;
import com.wattwise.model.BudgetApplianceBreakdown;
import com.wattwise.model.BudgetOptimizationSuggestion;
import com.wattwise.model.CategorizedApplianceRequest;
import com.wattwise.model.EnergyBudgetRequest;
import com.wattwise.model.EnergyBudgetResult;
import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.model.SavingsRequest;
import com.wattwise.model.SavingsResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Calculates monthly electricity budget utilization, calendar-aware baseline
 * expense forecasts, appliance-wise cost breakdowns, threshold alerts, and
 * rule-based optimization suggestions by reusing {@link EnergyCalculatorService}.
 */
public class EnergyBudgetService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final double MAX_MONTHLY_BUDGET = 10_000_000.0;
    private static final int MAX_CATEGORY_LENGTH = 40;
    private static final double THRESHOLD_APPROACHING = 70.0;
    private static final double THRESHOLD_WARNING = 90.0;
    private static final double THRESHOLD_EXCEEDED = 100.0;

    private final EnergyCalculatorService calculatorService;

    public EnergyBudgetService(EnergyCalculatorService calculatorService) {
        this.calculatorService = Objects.requireNonNull(
                calculatorService, "EnergyCalculatorService must not be null.");
    }

    /**
     * Validates budget inputs and computes utilization, calendar forecast,
     * sorted cost breakdown, threshold alert, and explainable optimization tips.
     * <p>
     * Basis convention: {@code estimatedMonthlyCost}, {@code budgetRemaining},
     * {@code utilizationPercent}, and {@link BudgetAlert} consistently use the
     * standard 30-day monthly equivalent from {@link EnergyCalculatorService},
     * while the calendar-aware forecast fields ({@code projectedMonthlyCost},
     * {@code projectedRemainingBudget}, {@code potentialOverspendingAmount}, and
     * {@code projectedStatusCode}) multiply daily expense by {@code YearMonth.lengthOfMonth()}.
     *
     * @param request monthly budget, tariff, optional month/mode, and appliances
     * @return structured budget analysis result
     */
    public EnergyBudgetResult analyzeBudget(EnergyBudgetRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Budget analysis request payload must not be null.");
        }

        double monthlyBudget = validateMonthlyBudget(request.monthlyBudget());
        YearMonth targetMonth = parseBudgetMonth(request.budgetMonth());
        String calculationMode = normalizeCalculationMode(request.calculationMode());
        List<CategorizedApplianceRequest> rawAppliances = request.appliances();

        if (rawAppliances == null || rawAppliances.isEmpty()) {
            throw new IllegalArgumentException("At least one household appliance is required for budget analysis.");
        }

        List<String> normalizedCategories = new ArrayList<>(rawAppliances.size());
        List<ApplianceItemRequest> baseItems = new ArrayList<>(rawAppliances.size());
        for (int i = 0; i < rawAppliances.size(); i++) {
            CategorizedApplianceRequest item = rawAppliances.get(i);
            if (item == null) {
                throw new IllegalArgumentException("Appliance #" + (i + 1) + " must not be null.");
            }
            normalizedCategories.add(normalizeCategory(item.category(), i));
            baseItems.add(new ApplianceItemRequest(
                    item.applianceName(),
                    item.powerWatts(),
                    item.hoursPerDay()));
        }

        // Reuse EnergyCalculatorService for core validation, kWh, and INR cost math.
        HouseholdAnalysisResult household = calculatorService.analyzeHousehold(
                new HouseholdAnalysisRequest(request.tariffPerKwh(), baseItems));

        BigDecimal budgetBd = BigDecimal.valueOf(monthlyBudget);
        BigDecimal monthlyCostBd = BigDecimal.valueOf(household.totalMonthlyCost());
        BigDecimal budgetRemainingBd = budgetBd.subtract(monthlyCostBd);
        double budgetRemaining = roundBd(budgetRemainingBd, 2);
        double utilizationPercent = computePercent(monthlyCostBd, budgetBd);

        // Calendar-aware forecast: calculate with unrounded daily kWh and daily cost internally,
        // then round only the final projected monthly figures.
        int daysInMonth = targetMonth.lengthOfMonth();
        BigDecimal daysBd = BigDecimal.valueOf(daysInMonth);
        BigDecimal thousand = BigDecimal.valueOf(1000);
        BigDecimal rawDailyKwhBd = BigDecimal.ZERO;
        for (ApplianceItemRequest item : baseItems) {
            BigDecimal itemDailyKwh = BigDecimal.valueOf(item.powerWatts())
                    .multiply(BigDecimal.valueOf(item.hoursPerDay()))
                    .divide(thousand, 10, RoundingMode.HALF_UP);
            rawDailyKwhBd = rawDailyKwhBd.add(itemDailyKwh);
        }
        BigDecimal rawDailyCostBd = rawDailyKwhBd.multiply(BigDecimal.valueOf(household.tariffPerKwh()));

        double projectedMonthlyKwh = roundBd(rawDailyKwhBd.multiply(daysBd), 3);
        BigDecimal projectedCostBd = rawDailyCostBd.multiply(daysBd).setScale(2, RoundingMode.HALF_UP);
        double projectedMonthlyCost = projectedCostBd.doubleValue();
        double projectedRemainingBudget = roundBd(budgetBd.subtract(projectedCostBd), 2);
        double potentialOverspending = roundBd(projectedCostBd.subtract(budgetBd).max(BigDecimal.ZERO), 2);
        double projectedUtilization = computePercent(projectedCostBd, budgetBd);
        StatusMeta projectedStatus = classifyStatus(projectedUtilization);

        String monthLabel = targetMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                + " " + targetMonth.getYear();

        String calculationBasisLabel = "SCHEDULED".equals(calculationMode)
                ? "Valid Smart Schedule Allocation"
                : "Registered Household Operating Hours";

        String forecastNote = "Baseline estimate (not a historical meter trend prediction): "
                + "projected from unrounded daily energy cost (≈ ₹" + formatMoney(household.totalDailyCost())
                + "/day; calculated at full daily precision before rounding the monthly total) × "
                + daysInMonth + " calendar days in " + monthLabel + ".";

        List<BudgetApplianceBreakdown> breakdown = buildBreakdown(
                normalizedCategories,
                household.appliances(),
                monthlyCostBd);

        List<BudgetOptimizationSuggestion> suggestions = buildOptimizationSuggestions(
                breakdown,
                household.tariffPerKwh(),
                calculationMode);

        BudgetAlert alert = buildAlert(
                utilizationPercent,
                monthlyBudget,
                household.totalMonthlyCost(),
                budgetRemaining,
                suggestions);

        return new EnergyBudgetResult(
                roundBd(budgetBd, 2),
                household.tariffPerKwh(),
                targetMonth.toString(),
                monthLabel,
                daysInMonth,
                calculationMode,
                calculationBasisLabel,
                "Baseline Estimate (No Historical Meter Data)",
                household.totalDailyKwh(),
                household.totalMonthlyKwh(),
                household.totalDailyCost(),
                household.totalMonthlyCost(),
                budgetRemaining,
                utilizationPercent,
                projectedMonthlyKwh,
                projectedMonthlyCost,
                projectedRemainingBudget,
                potentialOverspending,
                projectedUtilization,
                projectedStatus.code(),
                projectedStatus.title(),
                forecastNote,
                alert,
                breakdown,
                suggestions);
    }

    private List<BudgetApplianceBreakdown> buildBreakdown(
            List<String> categories,
            List<AnalysisResult> results,
            BigDecimal totalMonthlyCostBd) {

        List<CategorizedItem> items = new ArrayList<>(results.size());
        for (int i = 0; i < results.size(); i++) {
            items.add(new CategorizedItem(categories.get(i), results.get(i)));
        }

        items.sort((a, b) -> {
            int costCmp = Double.compare(b.result().monthlyCost(), a.result().monthlyCost());
            if (costCmp != 0) {
                return costCmp;
            }
            int kwhCmp = Double.compare(b.result().monthlyKwh(), a.result().monthlyKwh());
            if (kwhCmp != 0) {
                return kwhCmp;
            }
            return a.result().applianceName().compareToIgnoreCase(b.result().applianceName());
        });

        double topMonthlyCost = items.isEmpty() ? 0.0 : items.get(0).result().monthlyCost();
        List<BudgetApplianceBreakdown> breakdown = new ArrayList<>(items.size());

        for (int i = 0; i < items.size(); i++) {
            CategorizedItem entry = items.get(i);
            AnalysisResult r = entry.result();
            double contribution = totalMonthlyCostBd.compareTo(BigDecimal.ZERO) > 0
                    ? computePercent(BigDecimal.valueOf(r.monthlyCost()), totalMonthlyCostBd)
                    : 0.0;
            boolean isHighest = topMonthlyCost > 0.0 && Math.abs(r.monthlyCost() - topMonthlyCost) < 0.005;

            breakdown.add(new BudgetApplianceBreakdown(
                    i + 1,
                    r.applianceName(),
                    entry.category(),
                    r.powerWatts(),
                    r.hoursPerDay(),
                    r.dailyKwh(),
                    r.monthlyKwh(),
                    r.dailyCost(),
                    r.monthlyCost(),
                    contribution,
                    isHighest));
        }

        return List.copyOf(breakdown);
    }

    private List<BudgetOptimizationSuggestion> buildOptimizationSuggestions(
            List<BudgetApplianceBreakdown> breakdown,
            double tariffPerKwh,
            String calculationMode) {

        List<BudgetOptimizationSuggestion> suggestions = new ArrayList<>();
        if (tariffPerKwh <= 0.0) {
            return List.of();
        }

        boolean addedSchedulingTip = false;

        for (BudgetApplianceBreakdown item : breakdown) {
            if (suggestions.size() >= 4) {
                break;
            }
            double hours = item.hoursPerDay();
            if (hours <= 0.25 || item.monthlyCost() <= 0.0) {
                continue;
            }

            double suggestedHours;
            String ruleId;
            String changeText;
            String explanation;

            if (hours >= 20.0 && item.powerWatts() >= 100.0) {
                suggestedHours = roundHours(Math.max(0.0, hours - 2.0));
                ruleId = "DUTY_CYCLE";
                changeText = "Optimize duty cycle from " + formatHours(hours)
                        + " to " + formatHours(suggestedHours) + " hrs/day (-2 hrs effective load)";
                explanation = item.applianceName() + " runs nearly continuously (" + formatHours(hours)
                        + " hrs/day) at ₹" + formatMoney(item.monthlyCost())
                        + "/month. Using eco thermostat settings or timer-assisted compressor breaks "
                        + "can save an estimated ₹";
            } else if ("HOUSEHOLD".equals(calculationMode) && !addedSchedulingTip
                    && hours >= 2.0 && hours < 20.0 && item.powerWatts() >= 500.0) {
                double trim = hours >= 6.0 ? 1.5 : 1.0;
                suggestedHours = roundHours(Math.max(0.5, hours - trim));
                ruleId = "SMART_SCHEDULING";
                changeText = "Use Smart Scheduling to cap runtime from " + formatHours(hours)
                        + " to " + formatHours(suggestedHours) + " hrs/day (-" + formatHours(trim) + " hrs)";
                explanation = item.applianceName() + " contributes " + formatMoney(item.costContributionPercent())
                        + "% of your monthly bill (₹" + formatMoney(item.monthlyCost())
                        + "/month). Scheduling fixed/flexible operating windows in Smart Scheduling "
                        + "to trim " + formatHours(trim) + " hr(s)/day saves an estimated ₹";
                addedSchedulingTip = true;
            } else {
                double trim = hours >= 6.0 ? 2.0 : (hours >= 2.0 ? 1.0 : (hours >= 1.0 ? 0.5 : 0.25));
                suggestedHours = roundHours(Math.max(0.0, hours - trim));
                if (suggestedHours >= hours) {
                    continue;
                }
                ruleId = "REDUCE_RUNTIME";
                changeText = "Reduce daily usage from " + formatHours(hours)
                        + " to " + formatHours(suggestedHours) + " hrs/day (-" + formatHours(hours - suggestedHours) + " hrs)";
                explanation = item.applianceName() + " is a major contributor at ₹"
                        + formatMoney(item.monthlyCost()) + "/month (" + formatMoney(item.costContributionPercent())
                        + "% of total cost). Trimming daily runtime by " + formatHours(hours - suggestedHours)
                        + " hr(s) lowers estimated spending by ₹";
            }

            SavingsResult sim = calculatorService.simulateSavings(new SavingsRequest(
                    item.applianceName(),
                    item.powerWatts(),
                    hours,
                    suggestedHours,
                    tariffPerKwh));

            if (sim.monthlyCostSaved() <= 0.0) {
                continue;
            }

            suggestions.add(new BudgetOptimizationSuggestion(
                    ruleId,
                    item.applianceName(),
                    hours,
                    suggestedHours,
                    sim.originalMonthlyCost(),
                    sim.reducedMonthlyCost(),
                    sim.monthlyCostSaved(),
                    sim.monthlyKwhSaved(),
                    changeText,
                    explanation + formatMoney(sim.monthlyCostSaved())
                            + "/month (" + formatKwh(sim.monthlyKwhSaved())
                            + " kWh/month). Estimated only — not yet applied."));
        }

        return List.copyOf(suggestions);
    }

    private BudgetAlert buildAlert(
            double utilizationPercent,
            double monthlyBudget,
            double estimatedMonthlyCost,
            double budgetRemaining,
            List<BudgetOptimizationSuggestion> suggestions) {

        StatusMeta status = classifyStatus(utilizationPercent);
        double remainingAmount = Math.max(0.0, budgetRemaining);
        double exceededAmount = Math.max(0.0, roundBd(
                BigDecimal.valueOf(estimatedMonthlyCost).subtract(BigDecimal.valueOf(monthlyBudget)), 2));

        double totalPossibleSavings = suggestions.stream()
                .mapToDouble(BudgetOptimizationSuggestion::potentialMonthlySavings)
                .sum();
        totalPossibleSavings = roundBd(BigDecimal.valueOf(totalPossibleSavings), 2);

        String recommendedAction = switch (status.code()) {
            case "WITHIN_BUDGET" -> "Estimated spending (₹" + formatMoney(estimatedMonthlyCost)
                    + ") is safely below your ₹" + formatMoney(monthlyBudget)
                    + " budget with ₹" + formatMoney(remainingAmount)
                    + " remaining. Keep monitoring high-load appliances or use Smart Scheduling to maintain buffer.";
            case "APPROACHING_LIMIT" -> "You have reached " + formatMoney(utilizationPercent)
                    + "% of your monthly budget (₹" + formatMoney(remainingAmount)
                    + " remaining). Review your highest-cost appliances below to avoid crossing 90%.";
            case "BUDGET_WARNING" -> "Estimated bill (₹" + formatMoney(estimatedMonthlyCost)
                    + ") leaves only ₹" + formatMoney(remainingAmount)
                    + " before exceeding your ₹" + formatMoney(monthlyBudget)
                    + " limit." + (totalPossibleSavings > 0
                    ? " Applying the listed runtime reductions could save up to ₹" + formatMoney(totalPossibleSavings) + "/month."
                    : " Trim daily usage on top-cost appliances.");
            default -> "Estimated bill exceeds your ₹" + formatMoney(monthlyBudget)
                    + " budget by ₹" + formatMoney(exceededAmount) + "."
                    + (totalPossibleSavings > 0
                    ? " Consider applying the optimization suggestions below (estimated potential savings: ₹"
                    + formatMoney(totalPossibleSavings) + "/month)."
                    : " Reduce daily runtime on top-cost appliances or adjust Smart Scheduling durations.");
        };

        return new BudgetAlert(
                status.code(),
                status.severity(),
                status.title(),
                utilizationPercent,
                estimatedMonthlyCost,
                remainingAmount,
                exceededAmount,
                recommendedAction);
    }

    private static StatusMeta classifyStatus(double utilizationPercent) {
        if (utilizationPercent >= THRESHOLD_EXCEEDED) {
            return new StatusMeta("BUDGET_EXCEEDED", "danger", "Budget Exceeded");
        }
        if (utilizationPercent >= THRESHOLD_WARNING) {
            return new StatusMeta("BUDGET_WARNING", "warning", "Budget Warning");
        }
        if (utilizationPercent >= THRESHOLD_APPROACHING) {
            return new StatusMeta("APPROACHING_LIMIT", "info", "Approaching Budget Limit");
        }
        return new StatusMeta("WITHIN_BUDGET", "success", "Within Budget");
    }

    private static double validateMonthlyBudget(double rawBudget) {
        if (!Double.isFinite(rawBudget) || rawBudget <= 0.0 || rawBudget > MAX_MONTHLY_BUDGET) {
            throw new IllegalArgumentException(
                    "Monthly budget must be greater than ₹0 and at most ₹10,000,000.");
        }
        return rawBudget;
    }

    private static YearMonth parseBudgetMonth(String rawMonth) {
        if (rawMonth == null || rawMonth.isBlank()) {
            return YearMonth.now();
        }
        try {
            return YearMonth.parse(rawMonth.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(
                    "Budget month '" + rawMonth + "' must use YYYY-MM format (e.g., 2026-12).", ex);
        }
    }

    private static String normalizeCalculationMode(String rawMode) {
        if (rawMode == null || rawMode.isBlank()) {
            return "HOUSEHOLD";
        }
        String normalized = rawMode.trim().toUpperCase(Locale.ROOT);
        if (!"HOUSEHOLD".equals(normalized) && !"SCHEDULED".equals(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid calculationMode '" + rawMode + "'. Allowed values are HOUSEHOLD or SCHEDULED.");
        }
        return normalized;
    }

    private static String normalizeCategory(String rawCategory, int index) {
        if (rawCategory == null || rawCategory.isBlank()) {
            return "Other";
        }
        String trimmed = rawCategory.trim();
        if (trimmed.length() > MAX_CATEGORY_LENGTH) {
            throw new IllegalArgumentException(
                    "Appliance #" + (index + 1) + ": Category must be " + MAX_CATEGORY_LENGTH + " characters or fewer.");
        }
        return trimmed;
    }

    private static double computePercent(BigDecimal numerator, BigDecimal denominator) {
        if (denominator.compareTo(BigDecimal.ZERO) <= 0) {
            return 0.0;
        }
        return numerator.multiply(HUNDRED)
                .divide(denominator, 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static double roundBd(BigDecimal value, int scale) {
        return value.setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    private static double roundHours(double hours) {
        return BigDecimal.valueOf(hours).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static String formatMoney(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private static String formatKwh(double value) {
        return String.format(Locale.US, "%.3f", value);
    }

    private static String formatHours(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private record CategorizedItem(String category, AnalysisResult result) {
    }

    private record StatusMeta(String code, String severity, String title) {
    }
}
