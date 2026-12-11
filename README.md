# WattWise – Smart Household Energy Management System

**Live Application:** [https://wattwise-0bh5.onrender.com](https://wattwise-0bh5.onrender.com)

WattWise is a zero-dependency **Java 17** full-stack web application for household electricity estimation, appliance-level cost analytics, priority-based daily scheduling, monthly budget forecasting, and downloadable reporting. The backend uses Java's built-in `HttpServer` (`com.sun.net.httpserver.HttpServer`) and a custom dependency-free JSON codec to serve a responsive vanilla **HTML5, CSS3, and JavaScript** single-page dashboard from the same origin.

> **Estimation Notice:** All energy consumption (`kWh`), INR (`₹`) cost breakdowns, budget utilization alerts, and calendar-month projections are **baseline estimates** calculated from user-entered appliance wattage, daily operating hours, scheduling preferences, and electricity tariff. WattWise does not read live smart meters, payment gateways, or historical utility billing feeds.

---

## Live Demo

- **Production URL (Render / Docker):** [https://wattwise-0bh5.onrender.com](https://wattwise-0bh5.onrender.com)

---

## Problem Statement & Project Objectives

### Problem Statement
Residential electricity bills often arrive without appliance-level visibility, making it difficult for households to identify high-load contributors, test the financial impact of trimming runtime, avoid overlapping peak loads, or track whether current appliance habits fit within a monthly electricity budget.

### Project Objectives
- Provide an accurate, transparent, deterministic Java calculation engine for single-appliance and whole-household electricity estimation in Indian Rupees (`₹`).
- Deliver interactive visual analytics (rankings, category shares, and multi-period charts) without external frontend frameworks or chart libraries.
- Help users test usage-reduction scenarios and review explainable rule-based conservation suggestions.
- Schedule flexible, fixed-window, and always-on (`24/7`) appliances cleanly across a 24-hour timeline with strict preferred-window enforcement and conflict reporting.
- Track monthly electricity budgets with threshold alerts (`<70%`, `70%`, `90%`, `>=100%`), calendar-aware month projections, and rule-based cost-optimization tips.
- Persist household data, schedules, and budget results in browser `localStorage` with automatic stale-result invalidation whenever inputs change.

---

## Key Features

### 1. Electricity Bill Calculator
- Instant calculation for individual appliances from wattage (`1`–`100,000 W`), daily operating hours (`0`–`24 hrs/day`), and electricity tariff (`₹0`–`₹100/kWh`) via `POST /api/analyze`.
- Displays daily, monthly (`30`-day basis), and yearly (`365`-day basis) `kWh` and `₹` cost estimates alongside client-side and server-side validation.

### 2. Household Appliance Management
- Add, categorize (`Cooling`, `Kitchen`, `Lighting`, `Other`), search, filter, edit, and delete household appliances.
- Recomputes household totals automatically through `POST /api/analyze-household` (`1`–`100` appliances) and syncs overview KPIs and recent activity logs.

### 3. Energy Analytics
- Powered by `POST /api/advanced-analysis` (`AdvancedEnergyAnalysisService`).
- Ranks household appliances from highest to lowest monthly consumption, computes category totals and percentage shares, highlights the top energy consumer and top-3 share metrics, and renders custom theme-aware SVG line, bar, and donut charts (`charts.js`).

### 4. Savings Simulator
- Simulates reducing daily runtime (`targetHoursPerDay <= currentHoursPerDay`) for any registered appliance via `POST /api/savings`.
- Calculates daily, monthly, and yearly `kWh` saved, `₹` monetary savings, and percentage reduction with before-vs-after comparison views.

### 5. Rule-Based Recommendations
- Deterministic rules engine (`POST /api/recommendations`) that evaluates appliance power draw, continuous runtime, and household share without AI/ML models.
- Generates severity-tagged, actionable recommendations backed directly by `simulateSavings` math.

### 6. Intelligent Appliance Scheduling
- Priority-based 24-hour appliance scheduler (`POST /api/schedule`) built around Java `PriorityQueue` ordering (`HIGH` → `MEDIUM` → `LOW`, with earliest `preferredStartTime` as tie-breaker).
- Supports **Concurrent** mode (default) and **Exclusive Operation** mode (non-overlapping time slots).
- Handles **Always-On (`24/7`)** continuous appliances (such as refrigerators) in the background from `00:00–24:00` without blocking exclusive slots.
- Enforces **Fixed Window** reservations (rejecting overlapping fixed windows with HTTP `400`) and strictly respects configured preferred time windows—marking unplaceable appliances `UNSCHEDULED` with detailed conflict warnings rather than shifting them outside user preferences.
- Excludes `UNSCHEDULED` appliances from scheduled energy/cost totals and persists both preferences and generated schedule results in `localStorage` with automatic stale-result invalidation.

### 7. Energy Budget Management
- Monthly spending limit tracker in Indian Rupees (`₹`) with month selection (`YYYY-MM`) and `localStorage` persistence (`POST /api/budget/analyze`).
- **Two Calculation Modes:**
  - *Normal Household Estimate*: uses registered appliance daily hours.
  - *Scheduled Consumption Estimate*: integrates with the active, valid Smart Schedule result (automatically disabled/guarded when no valid schedule exists).
- **Dashboard & Calendar Forecast:** Computes `30`-day estimated spending, budget utilization percentage, remaining/exceeded balance, and calendar-aware month-end projections (`YearMonth.lengthOfMonth()` covering `28`/`29`/`30`/`31`-day months using full unrounded daily cost precision before final rounding).
- **Rule-Based Alert Engine:** Classifies budget health cleanly across `<70%` (*Within Budget*), `>=70%` (*Approaching Budget Limit*), `>=90%` (*Budget Warning*), and `>=100%` (*Budget Exceeded*).
- **Appliance Breakdown & Optimization Tips:** Lists appliances sorted descending by monthly cost contribution and suggests rule-based runtime/duty-cycle/scheduling adjustments with estimated monthly savings.

### 8. Reports and CSV Export
- Printable report preview summary (`window.print()` print-to-PDF support) and export download history tracking.
- Generates Excel-compatible CSV reports via `POST /api/export-csv` (`CsvReportService`) with a UTF-8 BOM (`\uFEFF`), CRLF (`\r\n`) line endings, RFC 4180 field escaping, and summary + appliance-level rows.
- JSON backup export and file restore utilities on the Settings view.

---

## Technology Stack

| Layer | Technology | Usage in WattWise |
|---|---|---|
| **Backend Runtime** | **Java 17** | Zero-external-dependency core application compiled with `--release 17` |
| **HTTP & Routing** | **Java built-in `HttpServer`** (`com.sun.net.httpserver.HttpServer`) | Fixed thread-pool server serving static frontend files and 8 JSON/CSV REST endpoints |
| **JSON Serialization** | Custom `JsonCodec.java` | Dependency-free recursive-descent JSON parser and type-safe response serializer |
| **Frontend UI** | **HTML5, CSS3, Vanilla JavaScript** | Same-origin SPA (`Fetch API`, responsive dark/light theme system, custom SVG charts) |
| **Client Persistence** | **Browser `localStorage`** | Persists household appliances, tariff, UI view/theme, schedule & budget configs, and snapshot-validated results |
| **Containerization** | **Docker** | Multi-stage `eclipse-temurin:17-jdk-jammy` build and non-root `eclipse-temurin:17-jre-jammy` runtime |
| **Cloud Hosting** | **Render** | Containerized web service bound dynamically to `0.0.0.0:$PORT` |

---

## System Architecture & API Endpoints

WattWise uses a layered, same-origin client-server architecture:

1. **Browser Frontend (`src/main/resources/static/`)**: Renders the 8-view dashboard shell (`index.html`, `styles.css`, `app.js`, `charts.js`), validates form controls, manages `localStorage` snapshots/invalidation, and invokes backend endpoints over relative `fetch('/api/...')` calls.
2. **HTTP Transport Layer (`com.wattwise.http`)**: `StaticFileHandler` serves UI assets on `GET`/`HEAD` (with `X-Content-Type-Options: nosniff` and `Cache-Control: no-cache`), while `AbstractJsonPostHandler` enforces `POST`, body size limits, JSON content handling, HTTP `400` validation responses, and HTTP `405` method guards.
3. **Domain & Service Layer (`com.wattwise.service`)**:
   - `EnergyCalculatorService`: core wattage/hours/tariff validation, kWh/INR math (`30`-day month, `365`-day year), savings simulation, and rule-based recommendations.
   - `AdvancedEnergyAnalysisService`: rankings, category aggregation (`"Other"` fallback), top-3 metrics, and insights.
   - `SchedulingService`: `PriorityQueue`-driven exclusive/concurrent 24-hour scheduling engine.
   - `EnergyBudgetService`: 30-day utilization, `YearMonth` calendar forecasting, rule-based alert classification, descending breakdown, and optimization suggestions.
   - `CsvReportService`: RFC 4180 UTF-8 BOM CSV generator.

### Available Endpoints

| Method | Path | Handler | Purpose |
|---|---|---|---|
| `GET` / `HEAD` | `/` (and `/styles.css`, `/app.js`, `/charts.js`) | `StaticFileHandler` | Serves the single-page web UI from classpath `/static` |
| `POST` | `/api/analyze` | `AnalyzeHandler` | Single-appliance daily, monthly, and yearly energy & `₹` cost calculation |
| `POST` | `/api/analyze-household` | `AnalyzeHouseholdHandler` | Multi-appliance household consumption breakdown and aggregate totals |
| `POST` | `/api/advanced-analysis` | `AdvancedAnalysisHandler` | Appliance rankings, category shares, averages, top-3 metrics, and insights |
| `POST` | `/api/savings` | `SavingsHandler` | Daily/monthly/yearly energy & cost savings simulation for reduced runtime |
| `POST` | `/api/recommendations` | `RecommendationsHandler` | Deterministic rule-based energy conservation recommendations |
| `POST` | `/api/schedule` | `SchedulingHandler` | Concurrent or exclusive priority-based 24-hour appliance scheduling |
| `POST` | `/api/budget/analyze` | `EnergyBudgetHandler` | Monthly budget utilization, calendar forecast, threshold alerts, and tips |
| `POST` | `/api/export-csv` | `ExportCsvHandler` | Downloads `wattwise-household-report.csv` (`text/csv; charset=utf-8`) |

*(All `POST` API endpoints validate JSON inputs strictly, return `400 Bad Request` on invalid fields/payloads, and return `405 Method Not Allowed` for non-`POST` requests.)*

---

## Project Folder Structure

```text
WattWise/
├── .dockerignore
├── .gitignore
├── Dockerfile
├── README.md
└── src/
    ├── main/
    │   ├── java/com/wattwise/
    │   │   ├── WattWiseApplication.java               # Entry point; registers HTTP contexts on 0.0.0.0:PORT
    │   │   ├── config/
    │   │   │   └── ServerConfig.java                  # Reads PORT env var (defaults to 8080)
    │   │   ├── http/
    │   │   │   ├── AbstractJsonPostHandler.java       # Shared POST validation, size limits & HTTP error mapping
    │   │   │   ├── AdvancedAnalysisHandler.java       # POST /api/advanced-analysis
    │   │   │   ├── AnalyzeHandler.java                # POST /api/analyze
    │   │   │   ├── AnalyzeHouseholdHandler.java       # POST /api/analyze-household
    │   │   │   ├── EnergyBudgetHandler.java           # POST /api/budget/analyze
    │   │   │   ├── ExportCsvHandler.java              # POST /api/export-csv
    │   │   │   ├── RecommendationsHandler.java        # POST /api/recommendations
    │   │   │   ├── SavingsHandler.java                # POST /api/savings
    │   │   │   ├── SchedulingHandler.java             # POST /api/schedule
    │   │   │   └── StaticFileHandler.java             # Serves static web assets safely
    │   │   ├── model/
    │   │   │   ├── AdvancedAnalysisRequest.java
    │   │   │   ├── AdvancedAnalysisResult.java
    │   │   │   ├── AnalysisResult.java
    │   │   │   ├── ApplianceItemRequest.java
    │   │   │   ├── ApplianceRankingEntry.java
    │   │   │   ├── ApplianceRequest.java
    │   │   │   ├── ApplianceScheduleRequest.java
    │   │   │   ├── BudgetAlert.java
    │   │   │   ├── BudgetApplianceBreakdown.java
    │   │   │   ├── BudgetOptimizationSuggestion.java
    │   │   │   ├── CategorizedApplianceRequest.java
    │   │   │   ├── CategoryAnalysisSummary.java
    │   │   │   ├── EnergyBudgetRequest.java
    │   │   │   ├── EnergyBudgetResult.java
    │   │   │   ├── HouseholdAnalysisRequest.java
    │   │   │   ├── HouseholdAnalysisResult.java
    │   │   │   ├── HouseholdSummaryMetrics.java
    │   │   │   ├── RecommendationItem.java
    │   │   │   ├── RecommendationsResult.java
    │   │   │   ├── SavingsRequest.java
    │   │   │   ├── SavingsResult.java
    │   │   │   ├── SchedulePriority.java
    │   │   │   ├── ScheduleResult.java
    │   │   │   ├── ScheduledAppliance.java
    │   │   │   └── SchedulingRequest.java
    │   │   ├── service/
    │   │   │   ├── AdvancedEnergyAnalysisService.java # Appliance rankings, categories & insight generation
    │   │   │   ├── CsvReportService.java              # UTF-8 BOM + CRLF RFC 4180 CSV exporter
    │   │   │   ├── EnergyBudgetService.java           # Budget utilization, calendar forecast, alerts & tips
    │   │   │   ├── EnergyCalculatorService.java       # Core validation, kWh/INR formulas, savings & rules
    │   │   │   ├── SchedulingException.java           # Domain validation exception for scheduling conflicts
    │   │   │   └── SchedulingService.java             # PriorityQueue concurrent/exclusive daily scheduler
    │   │   └── util/
    │   │       └── JsonCodec.java                     # Dependency-free JSON parser & serializer
    │   └── resources/
    │       └── static/
    │           ├── app.js                             # Navigation, API integration, validation & localStorage sync
    │           ├── charts.js                          # Custom SVG line, bar, and donut chart renderer
    │           ├── index.html                         # Responsive 8-module application shell
    │           └── styles.css                         # Dark/light theme styles, print CSS & responsive breakpoints
    └── test/
        └── java/com/wattwise/service/
            ├── EnergyBudgetServiceTest.java           # 7 unit test suites for budget math, forecasts & alerts
            └── SchedulingServiceTest.java             # 7 unit test suites for priorities, conflicts & windows
```

---

## Local Installation & Execution Instructions

### Prerequisites
- **JDK 17 or newer** (`javac` and `jar` with `--release 17` support)

### Windows (PowerShell)

```powershell
if (Test-Path out) { Remove-Item -Recurse -Force out }
New-Item -ItemType Directory -Path out | Out-Null
$sources = Get-ChildItem -Path src/main/java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -d out $sources
Copy-Item -Recurse -Force src/main/resources/static out/static
jar --create --file wattwise.jar --main-class com.wattwise.WattWiseApplication -C out .

# Run on default port 8080 (or set $env:PORT = "9090" before starting)
java -jar wattwise.jar
```

### Linux / macOS (Bash)

```bash
rm -rf out && mkdir -p out
find src/main/java -name "*.java" > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
cp -r src/main/resources/static out/static
jar --create --file wattwise.jar --main-class com.wattwise.WattWiseApplication -C out .

# Run on default port 8080 (or set PORT=9090)
java -jar wattwise.jar
```

Then open [http://localhost:8080](http://localhost:8080) in your browser.

---

## Deployment Information

- **Live Deployment:** [https://wattwise-0bh5.onrender.com](https://wattwise-0bh5.onrender.com)
- **Container Build (`Dockerfile`):**
  1. **Build Stage (`eclipse-temurin:17-jdk-jammy`):** Copies `src/`, compiles Java sources with `javac --release 17 -encoding UTF-8`, bundles `src/main/resources/static`, and packages `wattwise.jar`.
  2. **Runtime Stage (`eclipse-temurin:17-jre-jammy`):** Creates a non-root system user (`wattwise`, UID `10001`), copies only `wattwise.jar`, exposes port `8080`, and runs `CMD ["java", "-jar", "wattwise.jar"]`.
- **Render Hosting (`ServerConfig.java`):** Reads the platform-injected `PORT` environment variable (defaulting to `8080`) and binds to `0.0.0.0:$PORT`.

### Local Docker Verification

```bash
docker build -t wattwise .
docker run --rm -p 8080:8080 -e PORT=8080 wattwise
```

---

## Testing and Verification

### Running the Java Unit Test Suites

**Windows (PowerShell):**

```powershell
if (Test-Path out-test) { Remove-Item -Recurse -Force out-test }
New-Item -ItemType Directory -Path out-test | Out-Null
$allSources = Get-ChildItem -Path src/main/java, src/test/java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -d out-test $allSources
java -cp out-test com.wattwise.service.SchedulingServiceTest
java -cp out-test com.wattwise.service.EnergyBudgetServiceTest
Remove-Item -Recurse -Force out-test
```

**Linux / macOS (Bash):**

```bash
rm -rf out-test && mkdir -p out-test
find src/main/java src/test/java -name "*.java" > test-sources.txt
javac --release 17 -encoding UTF-8 -d out-test @test-sources.txt
java -cp out-test com.wattwise.service.SchedulingServiceTest
java -cp out-test com.wattwise.service.EnergyBudgetServiceTest
rm -rf out-test test-sources.txt
```

### Verification Coverage
- **Java Unit Tests:** `SchedulingServiceTest` (7 test suites covering concurrent/exclusive modes, `HIGH` → `MEDIUM` → `LOW` priority + start-time tie-breakers, fixed-window conflicts, always-on appliances, and strict preferred-window `UNSCHEDULED` handling) and `EnergyBudgetServiceTest` (7 test suites covering budget math, `28`/`29`/`30`/`31`-day calendar forecasts, `<70%`/`70%`/`90%`/`>=100%` alerts, descending breakdown sort, rule-based optimization tips, and `SCHEDULED` mode).
- **REST API & CSV Integration:** Verified HTTP `200`/`400`/`405` behavior across all 8 `POST` endpoints plus static asset routes (`GET /`, `HEAD /`, `404` & path-traversal protection) and RFC 4180 UTF-8 BOM CSV output.
- **Browser Persistence & Reload Safety:** Verified in headless Chrome across both `HOUSEHOLD` and `SCHEDULED` modes that saved configurations, Smart Scheduling results, and Energy Budget dashboards restore cleanly across page reloads without extra recalculation calls and invalidate automatically on input, appliance, schedule, or tariff changes.
- **JavaScript Syntax & Mobile CSS Checks:** Verified via `node --check` on `app.js` and `charts.js`, with responsive `@media` breakpoints and `-webkit-text-size-adjust: 100%` / `-webkit-backdrop-filter` fallbacks in `styles.css`.

---

## Limitations and Future Scope

### Current Limitations
- **Estimate-Only Calculations:** Power consumption, monthly costs, and forecasts are deterministic estimates derived from user-provided ratings and operating hours rather than actual utility bills or smart-meter telemetry.
- **Browser-Local Storage:** Household profiles, schedules, and budget configurations reside in browser `localStorage` on the local device (with JSON backup/restore provided in Settings) rather than a centralized server database or multi-user authentication system.
- **Flat Tariff & Static Rules:** Cost calculations assume a single flat `₹/kWh` tariff rate rather than multi-slab or time-of-use (ToU) utility billing tiers.

### Future Scope
- Support slab-based and time-of-use (ToU) electricity tariff schedules for peak vs. off-peak scheduling optimization.
- Optional backend database persistence and user accounts for cross-device synchronization.
- Historical monthly usage tracking and variance comparison against actual utility bills.
- Optional smart-plug / smart-meter telemetry import (CSV/API ingestion) to compare baseline estimates against metered readings.
