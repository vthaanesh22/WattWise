# WattWise — Household Energy Consumption and Savings Analyzer

A dependency-free **Java 17** web application built with Java's built-in `HttpServer` (`com.sun.net.httpserver.HttpServer`) and a vanilla **HTML5, CSS3, and JavaScript (Fetch API)** frontend served from the same origin.

## Project Structure

```text
WattWise/
├── Dockerfile
├── .dockerignore
├── README.md
└── src/
    └── main/
        ├── java/com/wattwise/
        │   ├── WattWiseApplication.java          # Entry point; binds HttpServer to 0.0.0.0:PORT
        │   ├── config/
        │   │   └── ServerConfig.java             # Reads PORT env var (defaults to 8080)
        │   ├── http/
        │   │   ├── AbstractJsonPostHandler.java  # Shared JSON POST handling & error responses
        │   │   ├── AdvancedAnalysisHandler.java  # POST /api/advanced-analysis JSON endpoint
        │   │   ├── AnalyzeHandler.java           # POST /api/analyze JSON endpoint
        │   │   ├── AnalyzeHouseholdHandler.java  # POST /api/analyze-household JSON endpoint
        │   │   ├── ExportCsvHandler.java         # POST /api/export-csv CSV download endpoint
        │   │   ├── RecommendationsHandler.java   # POST /api/recommendations rule-based endpoint
        │   │   ├── SavingsHandler.java           # POST /api/savings JSON endpoint
        │   │   └── StaticFileHandler.java        # Serves HTML, CSS, JS from /static
        │   ├── model/
        │   │   ├── AdvancedAnalysisRequest.java  # Java 17 record for advanced analysis input
        │   │   ├── AdvancedAnalysisResult.java   # Java 17 record for advanced analysis output
        │   │   ├── AnalysisResult.java           # Java 17 record for appliance output
        │   │   ├── ApplianceItemRequest.java     # Java 17 record for household item input
        │   │   ├── ApplianceRankingEntry.java    # Java 17 record for ranked appliance row
        │   │   ├── ApplianceRequest.java         # Java 17 record for single-appliance input
        │   │   ├── CategorizedApplianceRequest.java # Java 17 record for categorized input
        │   │   ├── CategoryAnalysisSummary.java  # Java 17 record for category aggregation
        │   │   ├── HouseholdAnalysisRequest.java # Java 17 record for household input
        │   │   ├── HouseholdAnalysisResult.java  # Java 17 record for household output
        │   │   ├── HouseholdSummaryMetrics.java  # Java 17 record for household averages & shares
        │   │   ├── RecommendationItem.java       # Java 17 record for rule-based recommendation
        │   │   ├── RecommendationsResult.java    # Java 17 record for recommendations summary
        │   │   ├── SavingsRequest.java           # Java 17 record for savings simulation input
        │   │   └── SavingsResult.java            # Java 17 record for savings simulation output
        │   ├── service/
        │   │   ├── AdvancedEnergyAnalysisService.java # Ranking, category totals & insights engine
        │   │   ├── CsvReportService.java         # Generates Excel-compatible UTF-8 BOM CSV reports
        │   │   └── EnergyCalculatorService.java  # Validates inputs and computes kWh, costs, savings & rules
        │   └── util/
        │       └── JsonCodec.java                # Dependency-free JSON parser and serializer
        └── resources/
            └── static/
                ├── index.html                    # 6-view WattWise dashboard shell (dark/light themes)
                ├── styles.css                    # Responsive dark navy & light SaaS design system
                ├── charts.js                     # Theme-aware SVG line, bar, and donut charts
                └── app.js                        # Navigation, localStorage sync & Fetch API client
```

## Key Configuration

- **Server Host & Port (`ServerConfig.java`)**: Reads the `PORT` environment variable and defaults to `8080` if unset or blank. Binds to `0.0.0.0` so containers and cloud platforms like Render can route traffic to it.
- **Same-Origin Architecture (`WattWiseApplication.java`)**:
  - `GET /` (and `/styles.css`, `/app.js`) is handled by `StaticFileHandler`, loading assets from classpath `static/` (or `src/main/resources/static/`).
  - `POST /api/analyze` is handled by `AnalyzeHandler` for single-appliance calculations.
  - `POST /api/analyze-household` is handled by `AnalyzeHouseholdHandler` for multi-appliance household calculations.
  - `POST /api/advanced-analysis` is handled by `AdvancedAnalysisHandler` for appliance rankings, category summaries, averages, and insights.
  - `POST /api/savings` is handled by `SavingsHandler` for energy and monetary savings simulations.
  - `POST /api/recommendations` is handled by `RecommendationsHandler` for deterministic rule-based recommendations.
  - `POST /api/export-csv` is handled by `ExportCsvHandler` to generate downloadable Excel-compatible CSV reports.
- **Java 17 Target (`Dockerfile`)**: Multi-stage build using `eclipse-temurin:17-jdk-jammy` (`javac --release 17`) and `eclipse-temurin:17-jre-jammy` for a minimal non-root runtime image.

## API Contract

`POST /api/analyze` (`Content-Type: application/json`)

Request:
```json
{
  "applianceName": "Air Conditioner",
  "powerWatts": 1500,
  "hoursPerDay": 8,
  "tariffPerKwh": 7.5
}
```

Response (`200 OK`):
```json
{
  "applianceName": "Air Conditioner",
  "powerWatts": 1500.0,
  "hoursPerDay": 8.0,
  "tariffPerKwh": 7.5,
  "dailyKwh": 12.0,
  "monthlyKwh": 360.0,
  "yearlyKwh": 4380.0,
  "dailyCost": 90.0,
  "monthlyCost": 2700.0,
  "yearlyCost": 32850.0
}
```

`POST /api/analyze-household` (`Content-Type: application/json`)

Request:
```json
{
  "tariffPerKwh": 7.5,
  "appliances": [
    { "applianceName": "Air Conditioner", "powerWatts": 1500, "hoursPerDay": 8 },
    { "applianceName": "Refrigerator", "powerWatts": 200, "hoursPerDay": 24 }
  ]
}
```

Response (`200 OK`): Returns `tariffPerKwh`, per-appliance `appliances` breakdown (`dailyKwh`, `monthlyKwh`, `yearlyKwh`, and cost fields), plus `totalDailyKwh`, `totalMonthlyKwh`, `totalYearlyKwh`, `totalDailyCost`, `totalMonthlyCost`, and `totalYearlyCost`.

## Build and Run Locally (Java 17)

### Windows (PowerShell)

```powershell
if (Test-Path out) { Remove-Item -Recurse -Force out }
New-Item -ItemType Directory -Path out | Out-Null
$sources = Get-ChildItem -Path src/main/java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
javac --release 17 -encoding UTF-8 -d out $sources
Copy-Item -Recurse -Force src/main/resources/static out/static
jar --create --file wattwise.jar --main-class com.wattwise.WattWiseApplication -C out .

# Run on default port 8080 (or set $env:PORT = "9090" first)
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

Open `http://localhost:8080` in your browser.

## Docker Build and Render Deployment

### Local Docker Verification (when Docker is installed)

```bash
docker build -t wattwise .
docker run --rm -p 8080:8080 -e PORT=8080 wattwise
```

### Deploying to Render

1. Push this repository (including `Dockerfile`, `.dockerignore`, and `src/`) to GitHub or GitLab.
2. In the Render dashboard, select **New +** -> **Web Service** and connect your repository.
3. Choose **Docker** as the Runtime/Environment (Render automatically detects the root `Dockerfile`).
4. Leave the start command empty so Render uses the `Dockerfile` `CMD ["java", "-jar", "wattwise.jar"]`.
5. Deploy. Render automatically provides the `PORT` environment variable, and WattWise binds to `0.0.0.0:$PORT`.
