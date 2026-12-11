package com.wattwise.service;

import com.wattwise.model.AdvancedAnalysisRequest;
import com.wattwise.model.AdvancedAnalysisResult;
import com.wattwise.model.AnalysisResult;
import com.wattwise.model.ApplianceItemRequest;
import com.wattwise.model.ApplianceRankingEntry;
import com.wattwise.model.CategorizedApplianceRequest;
import com.wattwise.model.CategoryAnalysisSummary;
import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.model.HouseholdSummaryMetrics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Performs advanced household energy analysis: appliance ranking, category-wise
 * aggregation, household summary averages/concentration, and deterministic
 * data-backed energy insights. Reuses {@link EnergyCalculatorService} for core
 * appliance and household calculations.
 */
public class AdvancedEnergyAnalysisService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final double SIGNIFICANT_SHARE_THRESHOLD = 25.0;
    private static final double HIGH_DAILY_KWH_THRESHOLD = 3.0;
    private static final int MAX_CATEGORY_LENGTH = 40;

    private final EnergyCalculatorService calculatorService;

    public AdvancedEnergyAnalysisService(EnergyCalculatorService calculatorService) {
        this.calculatorService = Objects.requireNonNull(
                calculatorService, "EnergyCalculatorService must not be null.");
    }

    /**
     * Runs the complete advanced energy analysis pipeline on the given household
     * appliances and tariff rate.
     *
     * @param request validated categorized appliance list and electricity tariff
     * @return ranked appliances, category summaries, household metrics, and insights
     */
    public AdvancedAnalysisResult analyze(AdvancedAnalysisRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request payload must not be null.");
        }
        List<CategorizedApplianceRequest> rawItems = request.appliances();
        if (rawItems == null || rawItems.isEmpty()) {
            throw new IllegalArgumentException("At least one appliance is required for advanced energy analysis.");
        }

        List<String> normalizedCategories = new ArrayList<>(rawItems.size());
        List<ApplianceItemRequest> baseItems = new ArrayList<>(rawItems.size());

        for (int i = 0; i < rawItems.size(); i++) {
            CategorizedApplianceRequest item = rawItems.get(i);
            if (item == null) {
                throw new IllegalArgumentException("Appliance #" + (i + 1) + " must not be null.");
            }
            normalizedCategories.add(normalizeCategory(item.category(), i));
            baseItems.add(new ApplianceItemRequest(
                    item.applianceName(),
                    item.powerWatts(),
                    item.hoursPerDay()));
        }

        // Delegate core validation and kWh/cost computation to EnergyCalculatorService.
        HouseholdAnalysisResult baseResult = calculatorService.analyzeHousehold(
                new HouseholdAnalysisRequest(request.tariffPerKwh(), baseItems));

        List<CategorizedCalculatedItem> computedItems = IntStream.range(0, baseResult.appliances().size())
                .mapToObj(i -> new CategorizedCalculatedItem(
                        normalizedCategories.get(i),
                        baseResult.appliances().get(i)))
                .toList();

        BigDecimal totalMonthlyKwhBd = BigDecimal.valueOf(baseResult.totalMonthlyKwh());

        // 1. Appliance Consumption Ranking (highest to lowest monthly kWh, tie-break by name).
        Comparator<CategorizedCalculatedItem> rankingComparator = Comparator
                .comparingDouble((CategorizedCalculatedItem c) -> c.result().monthlyKwh())
                .reversed()
                .thenComparing(c -> c.result().applianceName(), String.CASE_INSENSITIVE_ORDER);

        List<CategorizedCalculatedItem> sortedItems = computedItems.stream()
                .sorted(rankingComparator)
                .toList();

        List<ApplianceRankingEntry> rankings = IntStream.range(0, sortedItems.size())
                .mapToObj(i -> {
                    CategorizedCalculatedItem item = sortedItems.get(i);
                    AnalysisResult r = item.result();
                    double share = computeSharePercent(BigDecimal.valueOf(r.monthlyKwh()), totalMonthlyKwhBd);
                    return new ApplianceRankingEntry(
                            i + 1,
                            r.applianceName(),
                            item.category(),
                            r.powerWatts(),
                            r.hoursPerDay(),
                            r.dailyKwh(),
                            r.monthlyKwh(),
                            r.yearlyKwh(),
                            r.dailyCost(),
                            r.monthlyCost(),
                            r.yearlyCost(),
                            share);
                })
                .toList();

        // 2. Category-wise Energy Analysis using Stream groupingBy + BigDecimal aggregation.
        Map<String, List<CategorizedCalculatedItem>> groupedByCategory = computedItems.stream()
                .collect(Collectors.groupingBy(CategorizedCalculatedItem::category));

        List<CategoryAnalysisSummary> categories = groupedByCategory.entrySet().stream()
                .map(entry -> summarizeCategory(entry.getKey(), entry.getValue(), totalMonthlyKwhBd))
                .sorted(Comparator.comparingDouble(CategoryAnalysisSummary::monthlyKwh)
                        .reversed()
                        .thenComparing(CategoryAnalysisSummary::category, String.CASE_INSENSITIVE_ORDER))
                .toList();

        // 3. Household Consumption Summary (totals, averages, highest consumer, top-3 contribution).
        HouseholdSummaryMetrics summary = buildHouseholdSummary(baseResult, rankings);

        // 4. Automatic Energy Insights derived strictly from computed figures.
        List<String> insights = buildInsights(summary, rankings, categories);

        return new AdvancedAnalysisResult(
                baseResult.tariffPerKwh(),
                summary,
                rankings,
                categories,
                insights);
    }

    private static CategoryAnalysisSummary summarizeCategory(
            String category,
            List<CategorizedCalculatedItem> items,
            BigDecimal totalHouseholdMonthlyKwh) {

        BigDecimal dailyKwh = items.stream()
                .map(i -> BigDecimal.valueOf(i.result().dailyKwh()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal monthlyKwh = items.stream()
                .map(i -> BigDecimal.valueOf(i.result().monthlyKwh()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal yearlyKwh = items.stream()
                .map(i -> BigDecimal.valueOf(i.result().yearlyKwh()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal monthlyCost = items.stream()
                .map(i -> BigDecimal.valueOf(i.result().monthlyCost()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal yearlyCost = items.stream()
                .map(i -> BigDecimal.valueOf(i.result().yearlyCost()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        double sharePercent = computeSharePercent(monthlyKwh, totalHouseholdMonthlyKwh);

        return new CategoryAnalysisSummary(
                category,
                items.size(),
                roundBd(dailyKwh, 3),
                roundBd(monthlyKwh, 3),
                roundBd(yearlyKwh, 3),
                roundBd(monthlyCost, 2),
                roundBd(yearlyCost, 2),
                sharePercent);
    }

    private static HouseholdSummaryMetrics buildHouseholdSummary(
            HouseholdAnalysisResult base,
            List<ApplianceRankingEntry> rankings) {

        int count = rankings.size();
        BigDecimal countBd = BigDecimal.valueOf(count);

        BigDecimal avgDailyKwh = BigDecimal.valueOf(base.totalDailyKwh())
                .divide(countBd, 3, RoundingMode.HALF_UP);
        BigDecimal avgMonthlyKwh = BigDecimal.valueOf(base.totalMonthlyKwh())
                .divide(countBd, 3, RoundingMode.HALF_UP);
        BigDecimal avgMonthlyCost = BigDecimal.valueOf(base.totalMonthlyCost())
                .divide(countBd, 2, RoundingMode.HALF_UP);

        ApplianceRankingEntry highest = rankings.get(0);

        List<ApplianceRankingEntry> topThree = rankings.stream()
                .limit(3)
                .toList();

        BigDecimal topThreeMonthlyKwh = topThree.stream()
                .map(a -> BigDecimal.valueOf(a.monthlyKwh()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        double topThreeShare = computeSharePercent(
                topThreeMonthlyKwh,
                BigDecimal.valueOf(base.totalMonthlyKwh()));

        return new HouseholdSummaryMetrics(
                count,
                base.totalDailyKwh(),
                base.totalMonthlyKwh(),
                base.totalYearlyKwh(),
                base.totalDailyCost(),
                base.totalMonthlyCost(),
                base.totalYearlyCost(),
                avgDailyKwh.doubleValue(),
                avgMonthlyKwh.doubleValue(),
                avgMonthlyCost.doubleValue(),
                highest.applianceName(),
                highest.sharePercent(),
                topThree.size(),
                roundBd(topThreeMonthlyKwh, 3),
                topThreeShare);
    }

    private static List<String> buildInsights(
            HouseholdSummaryMetrics summary,
            List<ApplianceRankingEntry> rankings,
            List<CategoryAnalysisSummary> categories) {

        List<String> insights = new ArrayList<>();

        if (summary.totalMonthlyKwh() <= 0.0) {
            insights.add("All " + summary.applianceCount()
                    + " registered appliance(s) currently have 0 daily usage hours, resulting in 0.000 kWh estimated consumption.");
            return List.copyOf(insights);
        }

        ApplianceRankingEntry highest = rankings.get(0);
        if (rankings.size() == 1) {
            insights.add(highest.applianceName() + " is your only registered appliance, accounting for 100.00% ("
                    + formatKwh(highest.monthlyKwh()) + " kWh/month, ₹" + formatMoney(highest.monthlyCost())
                    + "/month) of estimated household demand.");
        } else {
            insights.add(highest.applianceName() + " is the highest-consuming appliance at "
                    + formatKwh(highest.monthlyKwh()) + " kWh/month (" + formatPct(highest.sharePercent())
                    + "% of total household consumption, ₹" + formatMoney(highest.monthlyCost()) + "/month).");
        }

        if (rankings.size() >= 3) {
            String topNames = rankings.stream()
                    .limit(3)
                    .map(ApplianceRankingEntry::applianceName)
                    .collect(Collectors.joining(", "));
            insights.add("Top 3 appliances (" + topNames + ") account for "
                    + formatPct(summary.topThreeSharePercent()) + "% ("
                    + formatKwh(summary.topThreeMonthlyKwh()) + " kWh/month) of household consumption.");
        }

        if (!categories.isEmpty()) {
            CategoryAnalysisSummary topCategory = categories.get(0);
            insights.add(topCategory.category() + " is the highest-consuming category at "
                    + formatKwh(topCategory.monthlyKwh()) + " kWh/month ("
                    + formatPct(topCategory.sharePercent()) + "% share across "
                    + topCategory.applianceCount() + " appliance"
                    + (topCategory.applianceCount() == 1 ? "" : "s") + ").");
        }

        List<ApplianceRankingEntry> significantLoads = rankings.stream()
                .filter(a -> a.sharePercent() >= SIGNIFICANT_SHARE_THRESHOLD || a.dailyKwh() >= HIGH_DAILY_KWH_THRESHOLD)
                .toList();

        if (rankings.size() > 1 && !significantLoads.isEmpty()) {
            String loadNames = significantLoads.stream()
                    .map(a -> a.applianceName() + " (" + formatPct(a.sharePercent()) + "%)")
                    .collect(Collectors.joining(", "));
            insights.add("Significant energy contributors (>=25% share or >=3.000 kWh/day): "
                    + loadNames + ". Prioritizing usage reductions on these appliances yields the largest impact.");
        }

        return List.copyOf(insights);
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

    private static double computeSharePercent(BigDecimal part, BigDecimal total) {
        if (total.compareTo(BigDecimal.ZERO) <= 0) {
            return 0.0;
        }
        return part.multiply(HUNDRED)
                .divide(total, 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static double roundBd(BigDecimal value, int scale) {
        return value.setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }

    private static String formatKwh(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatMoney(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String formatPct(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private record CategorizedCalculatedItem(String category, AnalysisResult result) {
    }
}
