# ⚡ WattWise – Smart Household Energy Management System

A full-stack household electricity management web application built with **Java 17** (`com.sun.net.httpserver.HttpServer`) and a responsive **HTML5, CSS3, and Vanilla JavaScript** dashboard. WattWise helps households estimate appliance energy bills, analyze consumption breakdowns, simulate runtime savings, schedule daily appliance usage, and track monthly electricity budgets in Indian Rupees (`₹`) using baseline estimates from user-entered appliance data.

---

## 📌 Features

- **🧮 Electricity Bill Calculator:** Calculate daily, 30-day monthly, and 365-day yearly `kWh` consumption and `₹` costs for individual appliances with full input validation.
- **🏠 Household Appliance Management:** Add, categorize (`Cooling`, `Kitchen`, `Lighting`, `Other`), search, filter, edit, and delete household appliances with real-time total recalculation.
- **📊 Energy Analytics:** View ranked appliance consumption lists, category share percentages, top-consumer highlights, and interactive theme-aware SVG line, bar, and donut charts.
- **💡 Savings Simulator:** Test reducing daily operating hours on any registered appliance to inspect potential daily, monthly, and yearly `kWh` and `₹` savings.
- **🧭 Rule-Based Recommendations:** Receive deterministic, explainable energy-saving tips derived directly from appliance power ratings, runtime, and household cost share.
- **⏱️ Intelligent Appliance Scheduling:** Schedule appliances across a 24-hour timeline using priority ordering (`HIGH` → `MEDIUM` → `LOW`), **Concurrent** or **Exclusive** operation, **Always-On (24/7)** background handling, **Fixed Window** reservations, and strict preferred-window conflict alerts.
- **💰 Energy Budget Management:** Set a monthly `₹` budget, monitor 30-day utilization and calendar-aware month-end expense forecasts, view rule-based threshold alerts (`70%` / `90%` / `100%`), compare `HOUSEHOLD` vs. `SCHEDULED` modes, and review cost-optimization suggestions.
- **📄 Reports & CSV Export:** Preview household summaries, print/save reports as PDF, manage JSON device backups, and download RFC 4180 Excel-compatible CSV reports (`UTF-8 BOM`).

---

## 🛠 Technologies Used

- **Backend:** Java 17 (zero external libraries, compiled with `--release 17`)
- **HTTP Server & JSON:** Java built-in `HttpServer` (`com.sun.net.httpserver.HttpServer`) and custom `JsonCodec`
- **Frontend:** HTML5, CSS3 (dark/light themes & responsive grid/flex layouts), Vanilla JavaScript (`Fetch API` & custom SVG charts)
- **Persistence:** Browser `localStorage` (with snapshot validation and automatic stale-result invalidation)
- **Containerization & Cloud:** Docker (multi-stage `eclipse-temurin:17` build) and Render

---

## 📂 Project Structure

```text
WattWise/
├── .dockerignore
├── .gitignore
├── Dockerfile
├── README.md
└── src/
    ├── main/
    │   ├── java/com/wattwise/
    │   │   ├── WattWiseApplication.java        # Entry point; registers HTTP routes on 0.0.0.0:PORT
    │   │   ├── config/ServerConfig.java        # Environment-aware PORT configuration (default 8080)
    │   │   ├── http/                           # HttpServer handlers (/api/* and static asset routing)
    │   │   ├── model/                          # Java 17 request/result records & Priority enum
    │   │   ├── service/                        # Calculator, Analytics, Scheduling, Budget & CSV services
    │   │   └── util/JsonCodec.java             # Dependency-free JSON parser & serializer
    │   └── resources/static/
    │       ├── index.html                      # 8-module single-page application shell
    │       ├── styles.css                      # Responsive dark/light SaaS styles & print CSS
    │       ├── app.js                          # Navigation, Fetch API client & localStorage sync
    │       └── charts.js                       # Custom SVG line, bar, and donut chart engine
    └── test/
        └── java/com/wattwise/service/
            ├── SchedulingServiceTest.java      # Unit test suites for 24-hour scheduling logic
            └── EnergyBudgetServiceTest.java    # Unit test suites for budget math, forecasts & alerts
```

---

## ▶️ Getting Started

### Prerequisites
- **Java Development Kit (JDK) 17** or newer
- Git *(optional: Docker for containerized runs)*

### Installation & Execution

1. **Clone the repository:**
   ```bash
   git clone https://github.com/vthaanesh22/javaproject.git
   cd javaproject
   ```

2. **Compile, bundle static assets, and build the JAR:**

   *Windows (PowerShell):*
   ```powershell
   if (Test-Path out) { Remove-Item -Recurse -Force out }
   New-Item -ItemType Directory -Path out | Out-Null
   $sources = Get-ChildItem -Path src/main/java -Recurse -Filter *.java | ForEach-Object { $_.FullName }
   javac --release 17 -encoding UTF-8 -d out $sources
   Copy-Item -Recurse -Force src/main/resources/static out/static
   jar --create --file wattwise.jar --main-class com.wattwise.WattWiseApplication -C out .
   ```

   *Linux / macOS (Bash):*
   ```bash
   rm -rf out && mkdir -p out
   find src/main/java -name "*.java" > sources.txt
   javac --release 17 -encoding UTF-8 -d out @sources.txt
   cp -r src/main/resources/static out/static
   jar --create --file wattwise.jar --main-class com.wattwise.WattWiseApplication -C out .
   ```

3. **Run the application:**
   ```bash
   java -jar wattwise.jar
   ```
   Open [http://localhost:8080](http://localhost:8080) in your browser.

4. **Run the Java unit test suites *(optional)*:**
   ```bash
   find src/main/java src/test/java -name "*.java" > test-sources.txt
   mkdir -p out-test && javac --release 17 -encoding UTF-8 -d out-test @test-sources.txt
   java -cp out-test com.wattwise.service.SchedulingServiceTest
   java -cp out-test com.wattwise.service.EnergyBudgetServiceTest
   ```

---

## 🖥️ Usage Demo

1. **Register Appliances & Set Tariff:**
   - Open **Settings** to configure your electricity rate (`₹/kWh`, default `₹7.50/kWh`).
   - Open **Appliances** to add devices (e.g., *Air Conditioner – 1500 W – 6 hrs/day*, *Refrigerator – 200 W – 24 hrs/day*).
2. **Calculate & Analyze Energy Consumption:**
   - Use **Dashboard** for quick single-appliance estimates or view **Energy Analytics** to inspect top consumers, category breakdowns, and interactive charts.
3. **Simulate Savings & View Recommendations:**
   - Open **Savings & Recommendations** to test reducing daily hours on high-load appliances or inspect rule-based reduction opportunities.
4. **Generate a Smart Schedule:**
   - Open **Smart Scheduling**, choose appliance priorities, preferred windows, Always-On flags, and **Concurrent** or **Exclusive** mode, then click **Generate Schedule**.
5. **Manage Your Monthly Budget & Export Reports:**
   - Open **Energy Budget Management**, enter a monthly limit (e.g., `₹5,000`), select the month and calculation basis (`HOUSEHOLD` or `SCHEDULED`), and click **Save & Analyze Budget** to view alerts, calendar projections, and cost-saving tips.
   - Visit **Reports** to download an Excel-ready CSV file or print a PDF summary.

> **Note:** All calculations, forecasts, and savings estimates are deterministic baseline figures computed from user-entered appliance ratings and tariff settings—not live smart-meter readings.

---

## 📈 Future Enhancements

The following capabilities are planned for future versions and are **not** currently implemented:

- [ ] **Slab & Time-of-Use Tariffs:** Support tiered utility billing slabs and peak/off-peak tariff schedules.
- [ ] **Server-Side Persistence:** Integrate a relational database (PostgreSQL/SQLite) and user accounts for multi-device sync alongside `localStorage`.
- [ ] **Historical Bill Tracking:** Store past monthly utility bills to compare baseline estimates against actual metered usage.
- [ ] **Smart-Meter Data Import:** Support optional CSV/API ingestion from smart plugs or utility meter exports.

---

## 🎯 Learning Outcomes

Through this project, I practiced and demonstrated:
- Structuring a modular **Java 17** backend using OOP principles, immutable records, domain services, and unit tests without external frameworks.
- Designing RESTful JSON/CSV HTTP handlers with strict validation and error mapping using Java's built-in `HttpServer`.
- Connecting a vanilla **HTML5/CSS3/JS** frontend to backend APIs via `Fetch API` while managing client-side state, `localStorage` snapshot restoration, and stale-data invalidation.
- Implementing deterministic energy cost math, priority-queue scheduling algorithms, and calendar-aware (`YearMonth`) budget forecasting.
- Containerizing a multi-stage Java application with **Docker** and deploying it to **Render**.

---

## 🌐 Live Demo

🔗 **[https://wattwise-0bh5.onrender.com](https://wattwise-0bh5.onrender.com)**

---

## 📄 License

No license file is currently included in this repository. All source files are provided for portfolio and educational review unless a license is added by the repository owner.

---

**Built with Java 17 & Vanilla Web Technologies ⚡**
