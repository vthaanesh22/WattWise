package com.wattwise;

import com.sun.net.httpserver.HttpServer;
import com.wattwise.config.ServerConfig;
import com.wattwise.http.AdvancedAnalysisHandler;
import com.wattwise.http.AnalyzeHandler;
import com.wattwise.http.AnalyzeHouseholdHandler;
import com.wattwise.http.EnergyBudgetHandler;
import com.wattwise.http.ExportCsvHandler;
import com.wattwise.http.RecommendationsHandler;
import com.wattwise.http.SavingsHandler;
import com.wattwise.http.SchedulingHandler;
import com.wattwise.http.StaticFileHandler;
import com.wattwise.service.AdvancedEnergyAnalysisService;
import com.wattwise.service.CsvReportService;
import com.wattwise.service.EnergyBudgetService;
import com.wattwise.service.EnergyCalculatorService;
import com.wattwise.service.SchedulingService;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Application entry point for the WattWise HTTP server.
 */
public final class WattWiseApplication {

    private WattWiseApplication() {
    }

    public static void main(String[] args) throws IOException {
        ServerConfig config = ServerConfig.fromEnvironment();
        EnergyCalculatorService calculatorService = new EnergyCalculatorService();
        AdvancedEnergyAnalysisService advancedAnalysisService = new AdvancedEnergyAnalysisService(calculatorService);
        SchedulingService schedulingService = new SchedulingService(calculatorService);
        EnergyBudgetService budgetService = new EnergyBudgetService(calculatorService);
        CsvReportService csvReportService = new CsvReportService();

        ExecutorService executor = Executors.newFixedThreadPool(8);
        HttpServer server = HttpServer.create(new InetSocketAddress(config.host(), config.port()), 0);
        server.createContext("/api/analyze", new AnalyzeHandler(calculatorService));
        server.createContext("/api/analyze-household", new AnalyzeHouseholdHandler(calculatorService));
        server.createContext("/api/advanced-analysis", new AdvancedAnalysisHandler(advancedAnalysisService));
        server.createContext("/api/savings", new SavingsHandler(calculatorService));
        server.createContext("/api/recommendations", new RecommendationsHandler(calculatorService));
        server.createContext("/api/schedule", new SchedulingHandler(schedulingService));
        server.createContext("/api/budget/analyze", new EnergyBudgetHandler(budgetService));
        server.createContext("/api/export-csv", new ExportCsvHandler(calculatorService, csvReportService));
        server.createContext("/", new StaticFileHandler());
        server.setExecutor(executor);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            server.stop(1);
            executor.shutdown();
        }));
        server.start();

        System.out.printf("WattWise server listening on http://%s:%d%n", config.host(), config.port());
    }
}
