package com.wattwise.util;

import com.wattwise.model.AdvancedAnalysisRequest;
import com.wattwise.model.AdvancedAnalysisResult;
import com.wattwise.model.AnalysisResult;
import com.wattwise.model.ApplianceItemRequest;
import com.wattwise.model.ApplianceRankingEntry;
import com.wattwise.model.ApplianceRequest;
import com.wattwise.model.ApplianceScheduleRequest;
import com.wattwise.model.BudgetAlert;
import com.wattwise.model.BudgetApplianceBreakdown;
import com.wattwise.model.BudgetOptimizationSuggestion;
import com.wattwise.model.CategorizedApplianceRequest;
import com.wattwise.model.CategoryAnalysisSummary;
import com.wattwise.model.EnergyBudgetRequest;
import com.wattwise.model.EnergyBudgetResult;
import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.model.HouseholdSummaryMetrics;
import com.wattwise.model.RecommendationItem;
import com.wattwise.model.RecommendationsResult;
import com.wattwise.model.SavingsRequest;
import com.wattwise.model.SavingsResult;
import com.wattwise.model.ScheduleResult;
import com.wattwise.model.ScheduledAppliance;
import com.wattwise.model.SchedulingRequest;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dependency-free JSON parser and serializer for WattWise API payloads.
 */
public final class JsonCodec {

    private JsonCodec() {
    }

    /**
     * Parses a JSON object payload into an {@link ApplianceRequest}.
     *
     * @param json raw JSON string
     * @return parsed appliance request
     * @throws IllegalArgumentException if the JSON syntax is invalid or required fields are missing
     */
    public static ApplianceRequest parseApplianceRequest(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must not be empty.");
        }

        Map<String, Object> fields = new Parser(json).parseObject();
        String applianceName = requireString(fields, "applianceName");
        double powerWatts = requireNumber(fields, "powerWatts");
        double hoursPerDay = requireNumber(fields, "hoursPerDay");
        double tariffPerKwh = requireNumber(fields, "tariffPerKwh");

        return new ApplianceRequest(applianceName, powerWatts, hoursPerDay, tariffPerKwh);
    }

    /**
     * Parses a JSON object payload into a {@link HouseholdAnalysisRequest}.
     *
     * @param json raw JSON string
     * @return parsed household request containing tariff and appliance items
     * @throws IllegalArgumentException if JSON syntax is invalid or required fields are missing
     */
    public static HouseholdAnalysisRequest parseHouseholdAnalysisRequest(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must not be empty.");
        }

        Map<String, Object> fields = new Parser(json).parseObject();
        double tariffPerKwh = requireNumber(fields, "tariffPerKwh");

        Object rawAppliances = fields.get("appliances");
        if (!(rawAppliances instanceof List<?> rawList)) {
            throw new IllegalArgumentException("Field 'appliances' must be a JSON array.");
        }

        List<ApplianceItemRequest> appliances = new ArrayList<>(rawList.size());
        for (int i = 0; i < rawList.size(); i++) {
            Object entry = rawList.get(i);
            if (!(entry instanceof Map<?, ?> rawMap)) {
                throw new IllegalArgumentException("Appliance at index " + i + " must be a JSON object.");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> itemFields = (Map<String, Object>) rawMap;
            String applianceName = requireString(itemFields, "applianceName");
            double powerWatts = requireNumber(itemFields, "powerWatts");
            double hoursPerDay = requireNumber(itemFields, "hoursPerDay");
            appliances.add(new ApplianceItemRequest(applianceName, powerWatts, hoursPerDay));
        }

        return new HouseholdAnalysisRequest(tariffPerKwh, appliances);
    }

    /**
     * Parses a JSON object payload into a {@link SavingsRequest}.
     *
     * @param json raw JSON string
     * @return parsed savings simulation request
     * @throws IllegalArgumentException if JSON syntax is invalid or required fields are missing
     */
    public static SavingsRequest parseSavingsRequest(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must not be empty.");
        }

        Map<String, Object> fields = new Parser(json).parseObject();
        String applianceName = requireString(fields, "applianceName");
        double powerWatts = requireNumber(fields, "powerWatts");
        double currentHoursPerDay = requireNumber(fields, "currentHoursPerDay");
        double targetHoursPerDay = requireNumber(fields, "targetHoursPerDay");
        double tariffPerKwh = requireNumber(fields, "tariffPerKwh");

        return new SavingsRequest(
                applianceName,
                powerWatts,
                currentHoursPerDay,
                targetHoursPerDay,
                tariffPerKwh
        );
    }

    /**
     * Parses a JSON object payload into an {@link AdvancedAnalysisRequest}.
     *
     * @param json raw JSON string
     * @return parsed advanced analysis request containing tariff and categorized appliances
     * @throws IllegalArgumentException if JSON syntax is invalid or required fields are missing
     */
    public static AdvancedAnalysisRequest parseAdvancedAnalysisRequest(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must not be empty.");
        }

        Map<String, Object> fields = new Parser(json).parseObject();
        double tariffPerKwh = requireNumber(fields, "tariffPerKwh");
        List<CategorizedApplianceRequest> appliances = parseCategorizedAppliances(fields.get("appliances"));
        return new AdvancedAnalysisRequest(tariffPerKwh, appliances);
    }

    /**
     * Parses a JSON object payload into an {@link EnergyBudgetRequest}.
     *
     * @param json raw JSON string
     * @return parsed energy budget analysis request
     * @throws IllegalArgumentException if JSON syntax is invalid or required fields are missing
     */
    public static EnergyBudgetRequest parseEnergyBudgetRequest(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must not be empty.");
        }

        Map<String, Object> fields = new Parser(json).parseObject();
        double monthlyBudget = requireNumber(fields, "monthlyBudget");
        double tariffPerKwh = requireNumber(fields, "tariffPerKwh");
        String budgetMonth = optionalString(fields, "budgetMonth");
        String calculationMode = optionalString(fields, "calculationMode");
        List<CategorizedApplianceRequest> appliances = parseCategorizedAppliances(fields.get("appliances"));

        return new EnergyBudgetRequest(monthlyBudget, tariffPerKwh, budgetMonth, calculationMode, appliances);
    }

    private static List<CategorizedApplianceRequest> parseCategorizedAppliances(Object rawAppliances) {
        if (!(rawAppliances instanceof List<?> rawList)) {
            throw new IllegalArgumentException("Field 'appliances' must be a JSON array.");
        }

        List<CategorizedApplianceRequest> appliances = new ArrayList<>(rawList.size());
        for (int i = 0; i < rawList.size(); i++) {
            Object entry = rawList.get(i);
            if (!(entry instanceof Map<?, ?> rawMap)) {
                throw new IllegalArgumentException("Appliance at index " + i + " must be a JSON object.");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> itemFields = (Map<String, Object>) rawMap;
            String applianceName = requireString(itemFields, "applianceName");
            String category = optionalString(itemFields, "category");
            double powerWatts = requireNumber(itemFields, "powerWatts");
            double hoursPerDay = requireNumber(itemFields, "hoursPerDay");
            appliances.add(new CategorizedApplianceRequest(applianceName, category, powerWatts, hoursPerDay));
        }
        return appliances;
    }

    /**
     * Parses a JSON object payload into a {@link SchedulingRequest}.
     *
     * @param json raw JSON string
     * @return parsed scheduling request containing tariff, exclusivity flag, and appliance preferences
     * @throws IllegalArgumentException if JSON syntax is invalid or required fields are missing
     */
    public static SchedulingRequest parseSchedulingRequest(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Request body must not be empty.");
        }

        Map<String, Object> fields = new Parser(json).parseObject();
        double tariffPerKwh = requireNumber(fields, "tariffPerKwh");
        boolean exclusiveOperation = optionalBoolean(fields, "exclusiveOperation", false);

        Object rawAppliances = fields.get("appliances");
        if (!(rawAppliances instanceof List<?> rawList)) {
            throw new IllegalArgumentException("Field 'appliances' must be a JSON array.");
        }

        List<ApplianceScheduleRequest> appliances = new ArrayList<>(rawList.size());
        for (int i = 0; i < rawList.size(); i++) {
            Object entry = rawList.get(i);
            if (!(entry instanceof Map<?, ?> rawMap)) {
                throw new IllegalArgumentException("Appliance at index " + i + " must be a JSON object.");
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> itemFields = (Map<String, Object>) rawMap;
            String applianceName = requireString(itemFields, "applianceName");
            String category = optionalString(itemFields, "category");
            double powerWatts = requireNumber(itemFields, "powerWatts");
            Double currentHoursPerDay = optionalNumber(itemFields, "currentHoursPerDay");
            String priority = requireString(itemFields, "priority");
            String preferredStartTime = requireString(itemFields, "preferredStartTime");
            String preferredEndTime = requireString(itemFields, "preferredEndTime");
            double requiredDurationHours = requireNumber(itemFields, "requiredDurationHours");
            boolean fixedWindow = optionalBoolean(itemFields, "fixedWindow", false);
            boolean continuous = optionalBoolean(itemFields, "continuous", false);
            appliances.add(new ApplianceScheduleRequest(
                    applianceName,
                    category,
                    powerWatts,
                    currentHoursPerDay,
                    priority,
                    preferredStartTime,
                    preferredEndTime,
                    requiredDurationHours,
                    fixedWindow,
                    continuous));
        }

        return new SchedulingRequest(tariffPerKwh, exclusiveOperation, appliances);
    }

    /**
     * Serializes an {@link AnalysisResult} into a JSON object string.
     */
    public static String toJson(AnalysisResult result) {
        StringBuilder sb = new StringBuilder(256);
        appendAnalysisResult(sb, result);
        return sb.toString();
    }

    /**
     * Serializes a {@link HouseholdAnalysisResult} into a JSON object string.
     */
    public static String toJson(HouseholdAnalysisResult result) {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), true);
        sb.append(",\"appliances\":[");
        List<AnalysisResult> items = result.appliances();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            appendAnalysisResult(sb, items.get(i));
        }
        sb.append(']');
        appendField(sb, "totalDailyKwh", result.totalDailyKwh(), false);
        appendField(sb, "totalMonthlyKwh", result.totalMonthlyKwh(), false);
        appendField(sb, "totalYearlyKwh", result.totalYearlyKwh(), false);
        appendField(sb, "totalDailyCost", result.totalDailyCost(), false);
        appendField(sb, "totalMonthlyCost", result.totalMonthlyCost(), false);
        appendField(sb, "totalYearlyCost", result.totalYearlyCost(), false);
        sb.append('}');
        return sb.toString();
    }

    /**
     * Serializes a {@link SavingsResult} into a JSON object string.
     */
    public static String toJson(SavingsResult result) {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        appendField(sb, "applianceName", result.applianceName(), true);
        appendField(sb, "powerWatts", result.powerWatts(), false);
        appendField(sb, "currentHoursPerDay", result.currentHoursPerDay(), false);
        appendField(sb, "targetHoursPerDay", result.targetHoursPerDay(), false);
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), false);
        appendField(sb, "originalDailyKwh", result.originalDailyKwh(), false);
        appendField(sb, "reducedDailyKwh", result.reducedDailyKwh(), false);
        appendField(sb, "originalMonthlyKwh", result.originalMonthlyKwh(), false);
        appendField(sb, "reducedMonthlyKwh", result.reducedMonthlyKwh(), false);
        appendField(sb, "originalYearlyKwh", result.originalYearlyKwh(), false);
        appendField(sb, "reducedYearlyKwh", result.reducedYearlyKwh(), false);
        appendField(sb, "originalDailyCost", result.originalDailyCost(), false);
        appendField(sb, "reducedDailyCost", result.reducedDailyCost(), false);
        appendField(sb, "originalMonthlyCost", result.originalMonthlyCost(), false);
        appendField(sb, "reducedMonthlyCost", result.reducedMonthlyCost(), false);
        appendField(sb, "originalYearlyCost", result.originalYearlyCost(), false);
        appendField(sb, "reducedYearlyCost", result.reducedYearlyCost(), false);
        appendField(sb, "dailyKwhSaved", result.dailyKwhSaved(), false);
        appendField(sb, "monthlyKwhSaved", result.monthlyKwhSaved(), false);
        appendField(sb, "yearlyKwhSaved", result.yearlyKwhSaved(), false);
        appendField(sb, "dailyCostSaved", result.dailyCostSaved(), false);
        appendField(sb, "monthlyCostSaved", result.monthlyCostSaved(), false);
        appendField(sb, "yearlyCostSaved", result.yearlyCostSaved(), false);
        appendField(sb, "reductionPercent", result.reductionPercent(), false);
        sb.append('}');
        return sb.toString();
    }

    /**
     * Serializes a {@link RecommendationsResult} into a JSON object string.
     */
    public static String toJson(RecommendationsResult result) {
        StringBuilder sb = new StringBuilder(512);
        sb.append('{');
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), true);
        appendField(sb, "highestConsumerName", result.highestConsumerName(), false);
        appendField(sb, "highestConsumerSharePercent", result.highestConsumerSharePercent(), false);
        appendField(sb, "totalPotentialMonthlyKwhSaved", result.totalPotentialMonthlyKwhSaved(), false);
        appendField(sb, "totalPotentialMonthlyCostSaved", result.totalPotentialMonthlyCostSaved(), false);
        sb.append(",\"recommendations\":[");
        List<RecommendationItem> items = result.recommendations();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            RecommendationItem item = items.get(i);
            sb.append('{');
            appendField(sb, "ruleId", item.ruleId(), true);
            appendField(sb, "severity", item.severity(), false);
            appendField(sb, "title", item.title(), false);
            appendField(sb, "description", item.description(), false);
            appendField(sb, "applianceName", item.applianceName(), false);
            appendField(sb, "currentHoursPerDay", item.currentHoursPerDay(), false);
            appendField(sb, "suggestedTargetHoursPerDay", item.suggestedTargetHoursPerDay(), false);
            appendField(sb, "sharePercent", item.sharePercent(), false);
            appendField(sb, "monthlyKwhSaved", item.monthlyKwhSaved(), false);
            appendField(sb, "yearlyKwhSaved", item.yearlyKwhSaved(), false);
            appendField(sb, "monthlyCostSaved", item.monthlyCostSaved(), false);
            appendField(sb, "yearlyCostSaved", item.yearlyCostSaved(), false);
            sb.append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    /**
     * Serializes an {@link AdvancedAnalysisResult} into a JSON object string.
     */
    public static String toJson(AdvancedAnalysisResult result) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append('{');
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), true);

        HouseholdSummaryMetrics summary = result.summary();
        sb.append(",\"summary\":{");
        appendField(sb, "applianceCount", summary.applianceCount(), true);
        appendField(sb, "totalDailyKwh", summary.totalDailyKwh(), false);
        appendField(sb, "totalMonthlyKwh", summary.totalMonthlyKwh(), false);
        appendField(sb, "totalYearlyKwh", summary.totalYearlyKwh(), false);
        appendField(sb, "totalDailyCost", summary.totalDailyCost(), false);
        appendField(sb, "totalMonthlyCost", summary.totalMonthlyCost(), false);
        appendField(sb, "totalYearlyCost", summary.totalYearlyCost(), false);
        appendField(sb, "averageDailyKwhPerAppliance", summary.averageDailyKwhPerAppliance(), false);
        appendField(sb, "averageMonthlyKwhPerAppliance", summary.averageMonthlyKwhPerAppliance(), false);
        appendField(sb, "averageMonthlyCostPerAppliance", summary.averageMonthlyCostPerAppliance(), false);
        appendField(sb, "highestConsumingAppliance", summary.highestConsumingAppliance(), false);
        appendField(sb, "highestConsumingSharePercent", summary.highestConsumingSharePercent(), false);
        appendField(sb, "topNCount", summary.topNCount(), false);
        appendField(sb, "topThreeMonthlyKwh", summary.topThreeMonthlyKwh(), false);
        appendField(sb, "topThreeSharePercent", summary.topThreeSharePercent(), false);
        sb.append('}');

        sb.append(",\"applianceRankings\":[");
        List<ApplianceRankingEntry> rankings = result.applianceRankings();
        for (int i = 0; i < rankings.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            ApplianceRankingEntry item = rankings.get(i);
            sb.append('{');
            appendField(sb, "rank", item.rank(), true);
            appendField(sb, "applianceName", item.applianceName(), false);
            appendField(sb, "category", item.category(), false);
            appendField(sb, "powerWatts", item.powerWatts(), false);
            appendField(sb, "hoursPerDay", item.hoursPerDay(), false);
            appendField(sb, "dailyKwh", item.dailyKwh(), false);
            appendField(sb, "monthlyKwh", item.monthlyKwh(), false);
            appendField(sb, "yearlyKwh", item.yearlyKwh(), false);
            appendField(sb, "dailyCost", item.dailyCost(), false);
            appendField(sb, "monthlyCost", item.monthlyCost(), false);
            appendField(sb, "yearlyCost", item.yearlyCost(), false);
            appendField(sb, "sharePercent", item.sharePercent(), false);
            sb.append('}');
        }
        sb.append(']');

        sb.append(",\"categoryBreakdown\":[");
        List<CategoryAnalysisSummary> categories = result.categoryBreakdown();
        for (int i = 0; i < categories.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            CategoryAnalysisSummary cat = categories.get(i);
            sb.append('{');
            appendField(sb, "category", cat.category(), true);
            appendField(sb, "applianceCount", cat.applianceCount(), false);
            appendField(sb, "dailyKwh", cat.dailyKwh(), false);
            appendField(sb, "monthlyKwh", cat.monthlyKwh(), false);
            appendField(sb, "yearlyKwh", cat.yearlyKwh(), false);
            appendField(sb, "monthlyCost", cat.monthlyCost(), false);
            appendField(sb, "yearlyCost", cat.yearlyCost(), false);
            appendField(sb, "sharePercent", cat.sharePercent(), false);
            sb.append('}');
        }
        sb.append(']');

        sb.append(",\"insights\":[");
        List<String> insights = result.insights();
        for (int i = 0; i < insights.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(escapeJson(insights.get(i))).append('"');
        }
        sb.append("]}");
        return sb.toString();
    }

    /**
     * Serializes a {@link ScheduleResult} into a JSON object string.
     */
    public static String toJson(ScheduleResult result) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append('{');
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), true);
        appendField(sb, "exclusiveOperation", result.exclusiveOperation(), false);
        appendField(sb, "scheduledCount", result.scheduledCount(), false);
        appendField(sb, "unscheduledCount", result.unscheduledCount(), false);
        appendField(sb, "continuousCount", result.continuousCount(), false);
        appendField(sb, "totalScheduledDailyKwh", result.totalScheduledDailyKwh(), false);
        appendField(sb, "totalScheduledMonthlyKwh", result.totalScheduledMonthlyKwh(), false);
        appendField(sb, "totalScheduledDailyCost", result.totalScheduledDailyCost(), false);
        appendField(sb, "totalScheduledMonthlyCost", result.totalScheduledMonthlyCost(), false);
        appendField(sb, "hasBaselineComparison", result.hasBaselineComparison(), false);
        appendField(sb, "baselineDailyKwh", result.baselineDailyKwh(), false);
        appendField(sb, "baselineMonthlyKwh", result.baselineMonthlyKwh(), false);
        appendField(sb, "baselineDailyCost", result.baselineDailyCost(), false);
        appendField(sb, "baselineMonthlyCost", result.baselineMonthlyCost(), false);
        appendField(sb, "dailyKwhDifference", result.dailyKwhDifference(), false);
        appendField(sb, "monthlyKwhDifference", result.monthlyKwhDifference(), false);
        appendField(sb, "dailyCostDifference", result.dailyCostDifference(), false);
        appendField(sb, "monthlyCostDifference", result.monthlyCostDifference(), false);

        sb.append(",\"conflictWarnings\":[");
        List<String> warnings = result.conflictWarnings();
        for (int i = 0; i < warnings.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(escapeJson(warnings.get(i))).append('"');
        }
        sb.append(']');

        sb.append(",\"scheduledAppliances\":[");
        List<ScheduledAppliance> items = result.scheduledAppliances();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            ScheduledAppliance item = items.get(i);
            sb.append('{');
            appendField(sb, "applianceName", item.applianceName(), true);
            appendField(sb, "category", item.category(), false);
            appendField(sb, "priority", item.priority(), false);
            appendField(sb, "powerWatts", item.powerWatts(), false);
            appendField(sb, "status", item.status(), false);
            appendField(sb, "scheduled", item.scheduled(), false);
            appendField(sb, "startTime", item.startTime(), false);
            appendField(sb, "endTime", item.endTime(), false);
            appendField(sb, "durationHours", item.durationHours(), false);
            appendField(sb, "unscheduledDurationHours", item.unscheduledDurationHours(), false);
            appendField(sb, "preferredStartTime", item.preferredStartTime(), false);
            appendField(sb, "preferredEndTime", item.preferredEndTime(), false);
            appendField(sb, "fixedWindow", item.fixedWindow(), false);
            appendField(sb, "continuous", item.continuous(), false);
            appendField(sb, "shiftedFromPreferred", item.shiftedFromPreferred(), false);
            appendField(sb, "conflictNote", item.conflictNote() == null ? "" : item.conflictNote(), false);
            appendField(sb, "dailyKwh", item.dailyKwh(), false);
            appendField(sb, "monthlyKwh", item.monthlyKwh(), false);
            appendField(sb, "dailyCost", item.dailyCost(), false);
            appendField(sb, "monthlyCost", item.monthlyCost(), false);
            sb.append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    /**
     * Serializes an {@link EnergyBudgetResult} into a JSON object string.
     */
    public static String toJson(EnergyBudgetResult result) {
        StringBuilder sb = new StringBuilder(1536);
        sb.append('{');
        appendField(sb, "monthlyBudget", result.monthlyBudget(), true);
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), false);
        appendField(sb, "budgetMonth", result.budgetMonth(), false);
        appendField(sb, "budgetMonthLabel", result.budgetMonthLabel(), false);
        appendField(sb, "daysInMonth", result.daysInMonth(), false);
        appendField(sb, "calculationMode", result.calculationMode(), false);
        appendField(sb, "calculationBasisLabel", result.calculationBasisLabel(), false);
        appendField(sb, "forecastBasisLabel", result.forecastBasisLabel(), false);
        appendField(sb, "estimatedDailyKwh", result.estimatedDailyKwh(), false);
        appendField(sb, "estimatedMonthlyKwh", result.estimatedMonthlyKwh(), false);
        appendField(sb, "estimatedDailyCost", result.estimatedDailyCost(), false);
        appendField(sb, "estimatedMonthlyCost", result.estimatedMonthlyCost(), false);
        appendField(sb, "budgetRemaining", result.budgetRemaining(), false);
        appendField(sb, "utilizationPercent", result.utilizationPercent(), false);
        appendField(sb, "projectedMonthlyKwh", result.projectedMonthlyKwh(), false);
        appendField(sb, "projectedMonthlyCost", result.projectedMonthlyCost(), false);
        appendField(sb, "projectedRemainingBudget", result.projectedRemainingBudget(), false);
        appendField(sb, "potentialOverspendingAmount", result.potentialOverspendingAmount(), false);
        appendField(sb, "projectedUtilizationPercent", result.projectedUtilizationPercent(), false);
        appendField(sb, "projectedStatusCode", result.projectedStatusCode(), false);
        appendField(sb, "projectedStatusTitle", result.projectedStatusTitle(), false);
        appendField(sb, "forecastNote", result.forecastNote(), false);

        BudgetAlert alert = result.alert();
        sb.append(",\"alert\":{");
        appendField(sb, "statusCode", alert.statusCode(), true);
        appendField(sb, "severity", alert.severity(), false);
        appendField(sb, "title", alert.title(), false);
        appendField(sb, "utilizationPercent", alert.utilizationPercent(), false);
        appendField(sb, "estimatedMonthlyCost", alert.estimatedMonthlyCost(), false);
        appendField(sb, "remainingAmount", alert.remainingAmount(), false);
        appendField(sb, "exceededAmount", alert.exceededAmount(), false);
        appendField(sb, "recommendedAction", alert.recommendedAction(), false);
        sb.append('}');

        sb.append(",\"applianceBreakdown\":[");
        List<BudgetApplianceBreakdown> breakdown = result.applianceBreakdown();
        for (int i = 0; i < breakdown.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            BudgetApplianceBreakdown item = breakdown.get(i);
            sb.append('{');
            appendField(sb, "rank", item.rank(), true);
            appendField(sb, "applianceName", item.applianceName(), false);
            appendField(sb, "category", item.category(), false);
            appendField(sb, "powerWatts", item.powerWatts(), false);
            appendField(sb, "hoursPerDay", item.hoursPerDay(), false);
            appendField(sb, "dailyKwh", item.dailyKwh(), false);
            appendField(sb, "monthlyKwh", item.monthlyKwh(), false);
            appendField(sb, "dailyCost", item.dailyCost(), false);
            appendField(sb, "monthlyCost", item.monthlyCost(), false);
            appendField(sb, "costContributionPercent", item.costContributionPercent(), false);
            appendField(sb, "highestCost", item.highestCost(), false);
            sb.append('}');
        }
        sb.append(']');

        sb.append(",\"optimizationSuggestions\":[");
        List<BudgetOptimizationSuggestion> suggestions = result.optimizationSuggestions();
        for (int i = 0; i < suggestions.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            BudgetOptimizationSuggestion s = suggestions.get(i);
            sb.append('{');
            appendField(sb, "ruleId", s.ruleId(), true);
            appendField(sb, "applianceName", s.applianceName(), false);
            appendField(sb, "currentHoursPerDay", s.currentHoursPerDay(), false);
            appendField(sb, "suggestedHoursPerDay", s.suggestedHoursPerDay(), false);
            appendField(sb, "currentMonthlyCost", s.currentMonthlyCost(), false);
            appendField(sb, "estimatedRevisedMonthlyCost", s.estimatedRevisedMonthlyCost(), false);
            appendField(sb, "potentialMonthlySavings", s.potentialMonthlySavings(), false);
            appendField(sb, "potentialMonthlyKwhSaved", s.potentialMonthlyKwhSaved(), false);
            appendField(sb, "suggestedChangeText", s.suggestedChangeText(), false);
            appendField(sb, "explanation", s.explanation(), false);
            sb.append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private static void appendAnalysisResult(StringBuilder sb, AnalysisResult result) {
        sb.append('{');
        appendField(sb, "applianceName", result.applianceName(), true);
        appendField(sb, "powerWatts", result.powerWatts(), false);
        appendField(sb, "hoursPerDay", result.hoursPerDay(), false);
        appendField(sb, "tariffPerKwh", result.tariffPerKwh(), false);
        appendField(sb, "dailyKwh", result.dailyKwh(), false);
        appendField(sb, "monthlyKwh", result.monthlyKwh(), false);
        appendField(sb, "yearlyKwh", result.yearlyKwh(), false);
        appendField(sb, "dailyCost", result.dailyCost(), false);
        appendField(sb, "monthlyCost", result.monthlyCost(), false);
        appendField(sb, "yearlyCost", result.yearlyCost(), false);
        sb.append('}');
    }

    /**
     * Serializes an error message into a JSON object {@code {"error":"..."}}.
     */
    public static String toErrorJson(String message) {
        String safe = message == null ? "Unexpected error" : message;
        return "{\"error\":\"" + escapeJson(safe) + "\"}";
    }

    private static void appendField(StringBuilder sb, String key, String value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(escapeJson(key)).append("\":\"").append(escapeJson(value)).append('"');
    }

    private static void appendField(StringBuilder sb, String key, double value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(escapeJson(key)).append("\":").append(value);
    }

    private static void appendField(StringBuilder sb, String key, int value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(escapeJson(key)).append("\":").append(value);
    }

    private static void appendField(StringBuilder sb, String key, boolean value, boolean first) {
        if (!first) {
            sb.append(',');
        }
        sb.append('"').append(escapeJson(key)).append("\":").append(value);
    }

    private static boolean optionalBoolean(Map<String, Object> fields, String key, boolean defaultValue) {
        Object value = fields.get(key);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        throw new IllegalArgumentException("Field '" + key + "' must be a boolean.");
    }

    private static Double optionalNumber(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof Number num) {
            return num.doubleValue();
        }
        throw new IllegalArgumentException("Field '" + key + "' must be a number.");
    }

    private static String optionalString(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (value == null) {
            return null;
        }
        if (value instanceof String str) {
            return str;
        }
        throw new IllegalArgumentException("Field '" + key + "' must be a string.");
    }

    private static String requireString(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (!(value instanceof String str)) {
            throw new IllegalArgumentException("Field '" + key + "' must be a string.");
        }
        return str;
    }

    private static double requireNumber(Map<String, Object> fields, String key) {
        Object value = fields.get(key);
        if (value instanceof Number num) {
            return num.doubleValue();
        }
        throw new IllegalArgumentException("Field '" + key + "' must be a number.");
    }

    private static String escapeJson(String value) {
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        sb.append(String.format("\\u%04x", (int) ch));
                    } else {
                        sb.append(ch);
                    }
                }
            }
        }
        return sb.toString();
    }

    private static final class Parser {
        private static final int MAX_DEPTH = 32;
        private final String input;
        private int pos;
        private int depth;

        Parser(String input) {
            this.input = input;
        }

        private void enterDepth() {
            depth++;
            if (depth > MAX_DEPTH) {
                throw error("JSON nesting exceeds maximum depth of " + MAX_DEPTH);
            }
        }

        private void exitDepth() {
            depth--;
        }

        Map<String, Object> parseObject() {
            skipWhitespace();
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (peek('}')) {
                pos++;
                skipWhitespace();
                ensureEnd();
                return map;
            }

            while (true) {
                skipWhitespace();
                String key = parseString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                Object value = parseValue();
                map.put(key, value);
                skipWhitespace();
                if (peek(',')) {
                    pos++;
                } else if (peek('}')) {
                    pos++;
                    break;
                } else {
                    throw error("Expected ',' or '}'");
                }
            }

            skipWhitespace();
            ensureEnd();
            return map;
        }

        private Object parseValue() {
            skipWhitespace();
            if (pos >= input.length()) {
                throw error("Unexpected end of JSON");
            }
            char ch = input.charAt(pos);
            if (ch == '"') {
                return parseString();
            }
            if (ch == '{') {
                return parseNestedObject();
            }
            if (ch == '[') {
                return parseArray();
            }
            if (ch == 't') {
                expectLiteral("true");
                return Boolean.TRUE;
            }
            if (ch == 'f') {
                expectLiteral("false");
                return Boolean.FALSE;
            }
            if (ch == 'n') {
                expectLiteral("null");
                return null;
            }
            if (ch == '-' || (ch >= '0' && ch <= '9')) {
                return parseNumber();
            }
            throw error("Unexpected character '" + ch + "'");
        }

        private Map<String, Object> parseNestedObject() {
            enterDepth();
            try {
                expect('{');
                Map<String, Object> map = new LinkedHashMap<>();
                skipWhitespace();
                if (peek('}')) {
                    pos++;
                    return map;
                }
                while (true) {
                    skipWhitespace();
                    String key = parseString();
                    skipWhitespace();
                    expect(':');
                    skipWhitespace();
                    map.put(key, parseValue());
                    skipWhitespace();
                    if (peek(',')) {
                        pos++;
                    } else if (peek('}')) {
                        pos++;
                        return map;
                    } else {
                        throw error("Expected ',' or '}'");
                    }
                }
            } finally {
                exitDepth();
            }
        }

        private Object parseArray() {
            enterDepth();
            try {
                expect('[');
                java.util.List<Object> list = new java.util.ArrayList<>();
                skipWhitespace();
                if (peek(']')) {
                    pos++;
                    return list;
                }
                while (true) {
                    skipWhitespace();
                    list.add(parseValue());
                    skipWhitespace();
                    if (peek(',')) {
                        pos++;
                    } else if (peek(']')) {
                        pos++;
                        return list;
                    } else {
                        throw error("Expected ',' or ']'");
                    }
                }
            } finally {
                exitDepth();
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < input.length()) {
                char ch = input.charAt(pos++);
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch == '\\') {
                    if (pos >= input.length()) {
                        throw error("Unterminated escape sequence");
                    }
                    char esc = input.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            if (pos + 4 > input.length()) {
                                throw error("Invalid unicode escape");
                            }
                            String hex = input.substring(pos, pos + 4);
                            pos += 4;
                            try {
                                sb.append((char) Integer.parseInt(hex, 16));
                            } catch (NumberFormatException ex) {
                                throw error("Invalid unicode escape: \\u" + hex);
                            }
                        }
                        default -> throw error("Invalid escape '\\" + esc + "'");
                    }
                } else if (ch < 0x20) {
                    throw error("Unescaped control character in string");
                } else {
                    sb.append(ch);
                }
            }
            throw error("Unterminated string");
        }

        private Number parseNumber() {
            int start = pos;
            if (peek('-')) {
                pos++;
            }
            if (pos >= input.length()) {
                throw error("Invalid number");
            }
            if (input.charAt(pos) == '0') {
                pos++;
            } else if (input.charAt(pos) >= '1' && input.charAt(pos) <= '9') {
                while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
                    pos++;
                }
            } else {
                throw error("Invalid number");
            }

            if (peek('.')) {
                pos++;
                if (pos >= input.length() || !Character.isDigit(input.charAt(pos))) {
                    throw error("Invalid decimal fraction");
                }
                while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
                    pos++;
                }
            }

            if (pos < input.length() && (input.charAt(pos) == 'e' || input.charAt(pos) == 'E')) {
                pos++;
                if (pos < input.length() && (input.charAt(pos) == '+' || input.charAt(pos) == '-')) {
                    pos++;
                }
                if (pos >= input.length() || !Character.isDigit(input.charAt(pos))) {
                    throw error("Invalid exponent");
                }
                while (pos < input.length() && Character.isDigit(input.charAt(pos))) {
                    pos++;
                }
            }

            String token = input.substring(start, pos);
            try {
                return Double.parseDouble(token);
            } catch (NumberFormatException ex) {
                throw error("Invalid number: " + token);
            }
        }

        private void expectLiteral(String literal) {
            if (!input.startsWith(literal, pos)) {
                throw error("Expected '" + literal + "'");
            }
            pos += literal.length();
        }

        private void expect(char expected) {
            if (pos >= input.length() || input.charAt(pos) != expected) {
                throw error("Expected '" + expected + "'");
            }
            pos++;
        }

        private boolean peek(char expected) {
            return pos < input.length() && input.charAt(pos) == expected;
        }

        private void skipWhitespace() {
            while (pos < input.length()) {
                char ch = input.charAt(pos);
                if (ch == ' ' || ch == '\t' || ch == '\n' || ch == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        private void ensureEnd() {
            if (pos != input.length()) {
                throw error("Unexpected trailing content");
            }
        }

        private IllegalArgumentException error(String detail) {
            return new IllegalArgumentException("Malformed JSON at position " + pos + ": " + detail);
        }
    }
}
