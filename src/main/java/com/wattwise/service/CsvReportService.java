package com.wattwise.service;

import com.wattwise.model.AnalysisResult;
import com.wattwise.model.HouseholdAnalysisResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Generates UTF-8 (with BOM) RFC 4180 CSV reports for Microsoft Excel compatibility.
 */
public class CsvReportService {

    private static final String CRLF = "\r\n";
    private static final String UTF8_BOM = "\uFEFF";

    /**
     * Builds a complete CSV report for the given household analysis result.
     *
     * @param analysis validated and computed household analysis
     * @return UTF-8 encoded CSV bytes prefixed with UTF-8 BOM for Excel
     */
    public byte[] generateHouseholdReport(HouseholdAnalysisResult analysis) {
        if (analysis == null) {
            throw new IllegalArgumentException("Household analysis result must not be null.");
        }

        String reportDate = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        StringBuilder csv = new StringBuilder(1024);
        csv.append(UTF8_BOM);

        appendRow(csv, "WattWise Household Energy Report");
        appendRow(csv, "Report Generation Date", reportDate);
        appendRow(csv, "Electricity Tariff (₹/kWh)", formatDecimal(analysis.tariffPerKwh(), 2));
        csv.append(CRLF);

        appendRow(csv,
                "Appliance Name",
                "Power Rating (Watts)",
                "Daily Usage (Hours)",
                "Daily Energy Consumption (kWh)",
                "Monthly Energy Consumption (kWh)",
                "Yearly Energy Consumption (kWh)",
                "Monthly Estimated Cost (₹)");

        for (AnalysisResult item : analysis.appliances()) {
            appendRow(csv,
                    item.applianceName(),
                    formatWattsOrHours(item.powerWatts()),
                    formatWattsOrHours(item.hoursPerDay()),
                    formatDecimal(item.dailyKwh(), 3),
                    formatDecimal(item.monthlyKwh(), 3),
                    formatDecimal(item.yearlyKwh(), 3),
                    formatDecimal(item.monthlyCost(), 2));
        }

        csv.append(CRLF);
        appendRow(csv, "Household Summary", "Value");
        appendRow(csv, "Total Daily Consumption (kWh)", formatDecimal(analysis.totalDailyKwh(), 3));
        appendRow(csv, "Total Monthly Consumption (kWh)", formatDecimal(analysis.totalMonthlyKwh(), 3));
        appendRow(csv, "Total Yearly Consumption (kWh)", formatDecimal(analysis.totalYearlyKwh(), 3));
        appendRow(csv, "Daily Estimated Cost (₹)", formatDecimal(analysis.totalDailyCost(), 2));
        appendRow(csv, "Monthly Estimated Cost (₹)", formatDecimal(analysis.totalMonthlyCost(), 2));
        appendRow(csv, "Yearly Estimated Cost (₹)", formatDecimal(analysis.totalYearlyCost(), 2));
        appendRow(csv, "Electricity Tariff (₹/kWh)", formatDecimal(analysis.tariffPerKwh(), 2));

        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuoting = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0
                || (!value.isEmpty() && (Character.isWhitespace(value.charAt(0))
                        || Character.isWhitespace(value.charAt(value.length() - 1))));
        if (!needsQuoting) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length() + 4);
        sb.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '"') {
                sb.append("\"\"");
            } else {
                sb.append(ch);
            }
        }
        sb.append('"');
        return sb.toString();
    }

    private static void appendRow(StringBuilder sb, String... columns) {
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(columns[i]));
        }
        sb.append(CRLF);
    }

    private static String formatDecimal(double value, int scale) {
        return BigDecimal.valueOf(value)
                .setScale(scale, RoundingMode.HALF_UP)
                .toPlainString();
    }

    private static String formatWattsOrHours(double value) {
        return BigDecimal.valueOf(value)
                .stripTrailingZeros()
                .toPlainString();
    }
}
