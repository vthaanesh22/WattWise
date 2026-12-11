package com.wattwise.service;

import com.wattwise.model.AnalysisResult;
import com.wattwise.model.ApplianceItemRequest;
import com.wattwise.model.ApplianceRequest;
import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.model.RecommendationItem;
import com.wattwise.model.RecommendationsResult;
import com.wattwise.model.SavingsRequest;
import com.wattwise.model.SavingsResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validates appliance parameters and computes electricity consumption and cost.
 */
public class EnergyCalculatorService {

    private static final double DAYS_PER_MONTH = 30.0;
    private static final double DAYS_PER_YEAR = 365.0;
    private static final double MAX_POWER_WATTS = 100_000.0;
    private static final double MAX_TARIFF_PER_KWH = 100.0;
    private static final int MAX_APPLIANCES = 100;

    /**
     * Calculates daily, 30-day monthly, and 365-day yearly kWh usage and cost
     * for the given appliance configuration.
     *
     * @param request validated appliance input
     * @return calculated consumption and cost breakdown
     */
    public AnalysisResult analyze(ApplianceRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request payload must not be null.");
        }

        String name = validateApplianceName(request.applianceName());
        double watts = validatePowerWatts(request.powerWatts());
        double hours = validateHoursPerDay(request.hoursPerDay());
        double tariff = validateTariff(request.tariffPerKwh());

        return computeApplianceResult(name, watts, hours, tariff);
    }

    /**
     * Validates a list of household appliances and a shared tariff rate, then
     * calculates individual and aggregated household energy consumption and cost.
     *
     * @param request validated household input
     * @return per-appliance results and household totals
     */
    public HouseholdAnalysisResult analyzeHousehold(HouseholdAnalysisRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request payload must not be null.");
        }

        double tariff = validateTariff(request.tariffPerKwh());
        List<ApplianceItemRequest> items = request.appliances();
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("At least one appliance is required.");
        }
        if (items.size() > MAX_APPLIANCES) {
            throw new IllegalArgumentException("At most " + MAX_APPLIANCES + " appliances are allowed per request.");
        }

        List<AnalysisResult> results = new ArrayList<>(items.size());
        BigDecimal rawTotalDailyKwh = BigDecimal.ZERO;
        BigDecimal thousand = BigDecimal.valueOf(1000);

        for (int i = 0; i < items.size(); i++) {
            ApplianceItemRequest item = items.get(i);
            if (item == null) {
                throw new IllegalArgumentException("Appliance #" + (i + 1) + " must not be null.");
            }
            try {
                String name = validateApplianceName(item.applianceName());
                double watts = validatePowerWatts(item.powerWatts());
                double hours = validateHoursPerDay(item.hoursPerDay());
                results.add(computeApplianceResult(name, watts, hours, tariff));
                BigDecimal itemDailyKwh = BigDecimal.valueOf(watts)
                        .multiply(BigDecimal.valueOf(hours))
                        .divide(thousand, 10, RoundingMode.HALF_UP);
                rawTotalDailyKwh = rawTotalDailyKwh.add(itemDailyKwh);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Appliance #" + (i + 1) + ": " + ex.getMessage(), ex);
            }
        }

        BigDecimal tariffBd = BigDecimal.valueOf(tariff);
        BigDecimal totalMonthlyKwh = rawTotalDailyKwh.multiply(BigDecimal.valueOf(DAYS_PER_MONTH));
        BigDecimal totalYearlyKwh = rawTotalDailyKwh.multiply(BigDecimal.valueOf(DAYS_PER_YEAR));
        BigDecimal totalDailyCost = rawTotalDailyKwh.multiply(tariffBd);
        BigDecimal totalMonthlyCost = totalMonthlyKwh.multiply(tariffBd);
        BigDecimal totalYearlyCost = totalYearlyKwh.multiply(tariffBd);

        return new HouseholdAnalysisResult(
                round(tariff, 4),
                List.copyOf(results),
                roundBd(rawTotalDailyKwh, 3),
                roundBd(totalMonthlyKwh, 3),
                roundBd(totalYearlyKwh, 3),
                roundBd(totalDailyCost, 2),
                roundBd(totalMonthlyCost, 2),
                roundBd(totalYearlyCost, 2)
        );
    }

    /**
     * Simulates energy and monetary savings when reducing an appliance's daily
     * operating hours from {@code currentHoursPerDay} to {@code targetHoursPerDay}.
     *
     * @param request validated savings simulation parameters
     * @return baseline, reduced, and saved energy/cost figures
     */
    public SavingsResult simulateSavings(SavingsRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request payload must not be null.");
        }

        String name = validateApplianceName(request.applianceName());
        double watts = validatePowerWatts(request.powerWatts());
        double currentHours = validateHoursPerDay(request.currentHoursPerDay());
        double targetHours = requireFinite(request.targetHoursPerDay(), "targetHoursPerDay");
        if (targetHours < 0 || targetHours > currentHours) {
            throw new IllegalArgumentException(
                    "Target daily usage must be between 0 and the current usage (" + currentHours + " hours).");
        }
        double tariff = validateTariff(request.tariffPerKwh());

        BigDecimal wattsBd = BigDecimal.valueOf(watts);
        BigDecimal currentHoursBd = BigDecimal.valueOf(currentHours);
        BigDecimal targetHoursBd = BigDecimal.valueOf(targetHours);
        BigDecimal tariffBd = BigDecimal.valueOf(tariff);

        BigDecimal thousand = BigDecimal.valueOf(1000);
        BigDecimal daysMonth = BigDecimal.valueOf(DAYS_PER_MONTH);
        BigDecimal daysYear = BigDecimal.valueOf(DAYS_PER_YEAR);

        BigDecimal originalDailyKwh = wattsBd.multiply(currentHoursBd)
                .divide(thousand, 10, RoundingMode.HALF_UP);
        BigDecimal reducedDailyKwh = wattsBd.multiply(targetHoursBd)
                .divide(thousand, 10, RoundingMode.HALF_UP);

        BigDecimal originalMonthlyKwh = originalDailyKwh.multiply(daysMonth);
        BigDecimal reducedMonthlyKwh = reducedDailyKwh.multiply(daysMonth);
        BigDecimal originalYearlyKwh = originalDailyKwh.multiply(daysYear);
        BigDecimal reducedYearlyKwh = reducedDailyKwh.multiply(daysYear);

        BigDecimal originalDailyCost = originalDailyKwh.multiply(tariffBd);
        BigDecimal reducedDailyCost = reducedDailyKwh.multiply(tariffBd);
        BigDecimal originalMonthlyCost = originalMonthlyKwh.multiply(tariffBd);
        BigDecimal reducedMonthlyCost = reducedMonthlyKwh.multiply(tariffBd);
        BigDecimal originalYearlyCost = originalYearlyKwh.multiply(tariffBd);
        BigDecimal reducedYearlyCost = reducedYearlyKwh.multiply(tariffBd);

        BigDecimal dailyKwhSaved = originalDailyKwh.subtract(reducedDailyKwh);
        BigDecimal monthlyKwhSaved = dailyKwhSaved.multiply(daysMonth);
        BigDecimal yearlyKwhSaved = dailyKwhSaved.multiply(daysYear);

        BigDecimal dailyCostSaved = dailyKwhSaved.multiply(tariffBd);
        BigDecimal monthlyCostSaved = monthlyKwhSaved.multiply(tariffBd);
        BigDecimal yearlyCostSaved = yearlyKwhSaved.multiply(tariffBd);

        BigDecimal reductionPercent = originalDailyKwh.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO
                : dailyKwhSaved.multiply(BigDecimal.valueOf(100))
                        .divide(originalDailyKwh, 2, RoundingMode.HALF_UP);

        return new SavingsResult(
                name,
                round(watts, 2),
                round(currentHours, 2),
                round(targetHours, 2),
                round(tariff, 4),
                roundBd(originalDailyKwh, 3),
                roundBd(reducedDailyKwh, 3),
                roundBd(originalMonthlyKwh, 3),
                roundBd(reducedMonthlyKwh, 3),
                roundBd(originalYearlyKwh, 3),
                roundBd(reducedYearlyKwh, 3),
                roundBd(originalDailyCost, 2),
                roundBd(reducedDailyCost, 2),
                roundBd(originalMonthlyCost, 2),
                roundBd(reducedMonthlyCost, 2),
                roundBd(originalYearlyCost, 2),
                roundBd(reducedYearlyCost, 2),
                roundBd(dailyKwhSaved, 3),
                roundBd(monthlyKwhSaved, 3),
                roundBd(yearlyKwhSaved, 3),
                roundBd(dailyCostSaved, 2),
                roundBd(monthlyCostSaved, 2),
                roundBd(yearlyCostSaved, 2),
                roundBd(reductionPercent, 2)
        );
    }

    /**
     * Evaluates deterministic rule-based energy-saving recommendations from
     * household appliance data and computes their exact impact using {@link #simulateSavings}.
     *
     * @param request validated household input
     * @return rule-based recommendations and total potential monthly savings
     */
    public RecommendationsResult generateRecommendations(HouseholdAnalysisRequest request) {
        HouseholdAnalysisResult analysis = analyzeHousehold(request);
        List<AnalysisResult> sorted = analysis.appliances().stream()
                .sorted(Comparator.comparingDouble(AnalysisResult::monthlyKwh).reversed())
                .toList();

        AnalysisResult highest = sorted.get(0);
        double totalMonthlyKwh = analysis.totalMonthlyKwh();
        double highestShare = computeSharePercent(highest.monthlyKwh(), totalMonthlyKwh);

        List<RecommendationItem> recommendations = new ArrayList<>();
        Set<Integer> usedIndices = new HashSet<>();

        if (highest.hoursPerDay() > 0) {
            double target = suggestTargetHours(highest.hoursPerDay(), highest.dailyKwh() >= 3.0 ? 2.0 : 1.0);
            SavingsResult sim = simulateSavings(new SavingsRequest(
                    highest.applianceName(),
                    highest.powerWatts(),
                    highest.hoursPerDay(),
                    target,
                    analysis.tariffPerKwh()));
            recommendations.add(new RecommendationItem(
                    "HIGHEST_CONSUMER",
                    highestShare >= 40.0 ? "high" : "medium",
                    "Reduce Peak Runtime on " + highest.applianceName(),
                    highest.applianceName() + " accounts for " + highestShare
                            + "% of your household consumption. Trimming daily use from "
                            + highest.hoursPerDay() + " hrs to " + target
                            + " hrs delivers the single largest bill reduction.",
                    highest.applianceName(),
                    highest.hoursPerDay(),
                    target,
                    highestShare,
                    sim.monthlyKwhSaved(),
                    sim.yearlyKwhSaved(),
                    sim.monthlyCostSaved(),
                    sim.yearlyCostSaved()));
            usedIndices.add(0);
        }

        for (int i = 1; i < sorted.size(); i++) {
            AnalysisResult item = sorted.get(i);
            if (item.hoursPerDay() <= 0) {
                continue;
            }
            double share = computeSharePercent(item.monthlyKwh(), totalMonthlyKwh);

            if (item.dailyKwh() >= 3.0 && item.hoursPerDay() >= 2.0) {
                double step = item.hoursPerDay() >= 8.0 ? 2.0 : 1.0;
                double target = suggestTargetHours(item.hoursPerDay(), step);
                SavingsResult sim = simulateSavings(new SavingsRequest(
                        item.applianceName(),
                        item.powerWatts(),
                        item.hoursPerDay(),
                        target,
                        analysis.tariffPerKwh()));
                recommendations.add(new RecommendationItem(
                        "HIGH_DAILY_LOAD",
                        "high",
                        "Trim High Daily Load: " + item.applianceName(),
                        item.applianceName() + " uses " + item.dailyKwh()
                                + " kWh/day (" + share + "% of household load). Reducing runtime by "
                                + round(item.hoursPerDay() - target, 2) + " hrs/day lowers monthly demand significantly.",
                        item.applianceName(),
                        item.hoursPerDay(),
                        target,
                        share,
                        sim.monthlyKwhSaved(),
                        sim.yearlyKwhSaved(),
                        sim.monthlyCostSaved(),
                        sim.yearlyCostSaved()));
                usedIndices.add(i);
            } else if (item.hoursPerDay() >= 18.0 && item.powerWatts() >= 100.0) {
                double target = suggestTargetHours(item.hoursPerDay(), 2.0);
                SavingsResult sim = simulateSavings(new SavingsRequest(
                        item.applianceName(),
                        item.powerWatts(),
                        item.hoursPerDay(),
                        target,
                        analysis.tariffPerKwh()));
                recommendations.add(new RecommendationItem(
                        "CONTINUOUS_RUNTIME",
                        "medium",
                        "Optimize Duty Cycle: " + item.applianceName(),
                        item.applianceName() + " runs " + item.hoursPerDay()
                                + " hrs/day. Using eco/timer scheduling to cut active duty by 2 hrs/day saves energy without sacrificing comfort.",
                        item.applianceName(),
                        item.hoursPerDay(),
                        target,
                        share,
                        sim.monthlyKwhSaved(),
                        sim.yearlyKwhSaved(),
                        sim.monthlyCostSaved(),
                        sim.yearlyCostSaved()));
                usedIndices.add(i);
            }
        }

        if (recommendations.size() < 2 && sorted.size() >= 2) {
            for (int i = 1; i < sorted.size(); i++) {
                if (usedIndices.contains(i)) {
                    continue;
                }
                AnalysisResult item = sorted.get(i);
                if (item.hoursPerDay() >= 1.0) {
                    double share = computeSharePercent(item.monthlyKwh(), totalMonthlyKwh);
                    double target = suggestTargetHours(item.hoursPerDay(), 1.0);
                    SavingsResult sim = simulateSavings(new SavingsRequest(
                            item.applianceName(),
                            item.powerWatts(),
                            item.hoursPerDay(),
                            target,
                            analysis.tariffPerKwh()));
                    recommendations.add(new RecommendationItem(
                            "SECONDARY_SAVING",
                            "low",
                            "Schedule Off-Time for " + item.applianceName(),
                            "Powering down " + item.applianceName() + " for 1 hour daily avoids unnecessary baseline draw ("
                                    + share + "% of household share).",
                            item.applianceName(),
                            item.hoursPerDay(),
                            target,
                            share,
                            sim.monthlyKwhSaved(),
                            sim.yearlyKwhSaved(),
                            sim.monthlyCostSaved(),
                            sim.yearlyCostSaved()));
                    break;
                }
            }
        }

        BigDecimal totalKwhSaved = BigDecimal.ZERO;
        BigDecimal totalCostSaved = BigDecimal.ZERO;
        for (RecommendationItem rec : recommendations) {
            totalKwhSaved = totalKwhSaved.add(BigDecimal.valueOf(rec.monthlyKwhSaved()));
            totalCostSaved = totalCostSaved.add(BigDecimal.valueOf(rec.monthlyCostSaved()));
        }

        return new RecommendationsResult(
                analysis.tariffPerKwh(),
                highest.applianceName(),
                highestShare,
                roundBd(totalKwhSaved, 3),
                roundBd(totalCostSaved, 2),
                List.copyOf(recommendations));
    }

    private static double suggestTargetHours(double currentHours, double desiredReduction) {
        if (currentHours <= 0) {
            return 0.0;
        }
        double candidate = currentHours > desiredReduction
                ? currentHours - desiredReduction
                : currentHours * 0.75;
        return round(Math.max(0.0, candidate), 2);
    }

    private static double computeSharePercent(double partKwh, double totalKwh) {
        if (totalKwh <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(partKwh)
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(totalKwh), 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static AnalysisResult computeApplianceResult(String name, double watts, double hours, double tariff) {
        BigDecimal dailyKwh = BigDecimal.valueOf(watts)
                .multiply(BigDecimal.valueOf(hours))
                .divide(BigDecimal.valueOf(1000), 10, RoundingMode.HALF_UP);
        BigDecimal monthlyKwh = dailyKwh.multiply(BigDecimal.valueOf(DAYS_PER_MONTH));
        BigDecimal yearlyKwh = dailyKwh.multiply(BigDecimal.valueOf(DAYS_PER_YEAR));

        BigDecimal tariffBd = BigDecimal.valueOf(tariff);
        BigDecimal dailyCost = dailyKwh.multiply(tariffBd);
        BigDecimal monthlyCost = monthlyKwh.multiply(tariffBd);
        BigDecimal yearlyCost = yearlyKwh.multiply(tariffBd);

        return new AnalysisResult(
                name,
                round(watts, 2),
                round(hours, 2),
                round(tariff, 4),
                roundBd(dailyKwh, 3),
                roundBd(monthlyKwh, 3),
                roundBd(yearlyKwh, 3),
                roundBd(dailyCost, 2),
                roundBd(monthlyCost, 2),
                roundBd(yearlyCost, 2)
        );
    }

    private static String validateApplianceName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Appliance name is required.");
        }
        if (name.length() > 80) {
            throw new IllegalArgumentException("Appliance name must be 80 characters or fewer.");
        }
        return name;
    }

    private static double validatePowerWatts(double rawWatts) {
        double watts = requireFinite(rawWatts, "powerWatts");
        if (watts <= 0 || watts > MAX_POWER_WATTS) {
            throw new IllegalArgumentException("Power rating must be greater than 0 and at most 100,000 W.");
        }
        return watts;
    }

    private static double validateHoursPerDay(double rawHours) {
        double hours = requireFinite(rawHours, "hoursPerDay");
        if (hours < 0 || hours > 24) {
            throw new IllegalArgumentException("Daily usage must be between 0 and 24 hours.");
        }
        return hours;
    }

    private static double validateTariff(double rawTariff) {
        double tariff = requireFinite(rawTariff, "tariffPerKwh");
        if (tariff < 0 || tariff > MAX_TARIFF_PER_KWH) {
            throw new IllegalArgumentException("Electricity rate must be between 0 and 100 per kWh.");
        }
        return tariff;
    }

    private static double requireFinite(double value, String fieldName) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(fieldName + " must be a finite number.");
        }
        return value;
    }

    private static double round(double value, int scale) {
        return roundBd(BigDecimal.valueOf(value), scale);
    }

    private static double roundBd(BigDecimal value, int scale) {
        return value.setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
