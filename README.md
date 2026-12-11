# ⚡ WattWise – Smart Household Energy Management System

**WattWise** is a Java-based full-stack web application designed to simplify household electricity management. It helps users monitor appliance-level energy consumption, calculate electricity costs, and analyze household energy usage. The application provides tools for savings simulation, intelligent appliance scheduling, energy recommendations, and monthly budget management.

## 📘 About

WattWise is a household energy management platform designed to help users make informed decisions about their electricity consumption.

Managing household electricity expenses can be challenging without proper monitoring of appliance usage, energy consumption, and changing costs. WattWise addresses these challenges by bringing essential electricity management tools together in one centralized application.

Through its integrated modules, WattWise enables users to:

- 🧮 Calculate electricity bills based on appliance power ratings and usage hours.
- 🏠 Manage household appliances and monitor their energy consumption.
- 📊 Analyze appliance-wise electricity usage and cost breakdowns.
- 💰 Simulate potential savings by adjusting appliance operating hours.
- 💡 Receive energy-saving recommendations.
- 📅 Schedule appliance operations and identify scheduling conflicts.
- 📄 Generate electricity reports and export consumption data.
- 🎯 Set monthly electricity budgets and track estimated expenses.

## ✨ Features

- 🧮 **Electricity Bill Calculator** – Calculate daily, monthly, and yearly electricity consumption and estimated costs.
- 🏠 **Household Appliance Management** – Add, edit, organize, and manage household appliances.
- 📊 **Energy Analytics** – Visualize appliance-wise consumption, energy distribution, and electricity expenses.
- 💰 **Savings Simulator** – Estimate potential savings by modifying appliance usage hours.
- 💡 **Smart Recommendations** – Receive rule-based suggestions to improve energy efficiency.
- 📅 **Intelligent Appliance Scheduling** – Schedule appliances with priority-based execution, operating modes, and conflict detection.
- 📄 **Reports & CSV Export** – Generate household energy reports and download consumption data.
- 🎯 **Energy Budget Management** – Set monthly electricity budgets, monitor utilization, and estimate month-end expenses.

## 🛠️ Tech Stack

### Backend
- Java 17
- Java Built-in HTTP Server (`com.sun.net.httpserver.HttpServer`)
- JSON Processing

### Frontend
- HTML5
- CSS3
- Vanilla JavaScript
- SVG Charts

### Data Persistence
- Browser LocalStorage
- JSON Backup and Restore

### Testing
- Java Service Tests
- Node.js
- Headless Chrome

### Deployment & Tools
- Docker
- Render
- Git
- GitHub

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

## 🌐 Live Demo

🔗 **[https://wattwise-0bh5.onrender.com](https://wattwise-0bh5.onrender.com)**


## 🔮 Future Enhancements

- ⚡ Integrate smart meters for real-time electricity consumption monitoring.
- 📈 Introduce historical electricity usage tracking and monthly comparisons.
- 🤖 Implement advanced energy consumption forecasting.
- 💡 Enhance personalized energy-saving recommendations.
- 🏷️ Support electricity tariff slabs and time-of-use pricing.

## 📄 License

This project is licensed under the MIT License and is primarily intended for educational use.
