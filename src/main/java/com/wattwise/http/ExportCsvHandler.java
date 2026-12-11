package com.wattwise.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.wattwise.model.HouseholdAnalysisRequest;
import com.wattwise.model.HouseholdAnalysisResult;
import com.wattwise.service.CsvReportService;
import com.wattwise.service.EnergyCalculatorService;
import com.wattwise.util.JsonCodec;

import java.io.IOException;

/**
 * Handles {@code POST /api/export-csv} requests by validating household inputs,
 * computing consumption and cost totals in Java, and returning a downloadable CSV report.
 */
public class ExportCsvHandler implements HttpHandler {

    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final String REPORT_FILENAME = "wattwise-household-report.csv";

    private final EnergyCalculatorService calculatorService;
    private final CsvReportService csvReportService;

    public ExportCsvHandler(EnergyCalculatorService calculatorService, CsvReportService csvReportService) {
        this.calculatorService = calculatorService;
        this.csvReportService = csvReportService;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.getResponseHeaders().set("Allow", "POST");
            AbstractJsonPostHandler.sendJson(
                    exchange, 405, JsonCodec.toErrorJson("Method not allowed. Use POST."));
            return;
        }

        try {
            String body = AbstractJsonPostHandler.readBody(exchange.getRequestBody(), MAX_BODY_BYTES);
            HouseholdAnalysisRequest request = JsonCodec.parseHouseholdAnalysisRequest(body);
            HouseholdAnalysisResult analysis = calculatorService.analyzeHousehold(request);
            byte[] csvBytes = csvReportService.generateHouseholdReport(analysis);

            exchange.getResponseHeaders().set(
                    "Content-Disposition",
                    "attachment; filename=\"" + REPORT_FILENAME + "\"");
            AbstractJsonPostHandler.sendBytes(exchange, 200, "text/csv; charset=utf-8", csvBytes);
        } catch (IllegalArgumentException ex) {
            AbstractJsonPostHandler.sendJson(exchange, 400, JsonCodec.toErrorJson(ex.getMessage()));
        } catch (Exception ex) {
            AbstractJsonPostHandler.sendJson(exchange, 500, JsonCodec.toErrorJson("Internal server error."));
        }
    }
}
