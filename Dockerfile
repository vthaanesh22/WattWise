# Stage 1: Compile Java 17 bytecode and package runnable JAR
FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /app

COPY src ./src

RUN mkdir -p out && \
    find src/main/java -name "*.java" > sources.txt && \
    javac --release 17 -encoding UTF-8 -d out @sources.txt && \
    cp -r src/main/resources/static out/static && \
    jar --create --file wattwise.jar --main-class com.wattwise.WattWiseApplication -C out .

# Stage 2: Minimal Java 17 runtime for Render
FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app

RUN useradd --system --uid 10001 wattwise
COPY --from=build /app/wattwise.jar ./wattwise.jar

USER wattwise
EXPOSE 8080

CMD ["java", "-jar", "wattwise.jar"]
