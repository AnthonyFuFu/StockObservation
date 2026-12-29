# syntax=docker/dockerfile:1
# StockObservation 正式環境 Image（Spring Boot 4 WebFlux / Java 21）
#
#   docker build -t stock-observation .
#
# 資料庫帳密與 Finnhub API Key 只在執行時以環境變數提供
# （SPRING_R2DBC_USERNAME、SPRING_R2DBC_PASSWORD、FINNHUB_APIKEY）。

# ---- 建置 ----
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src

COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src src
# 測試由 GitHub Actions 執行，建置 Image 時略過
RUN ./mvnw -B -q package -DskipTests \
 && cp target/*.jar /src/app.jar

# ---- 執行 ----
FROM eclipse-temurin:21-jre-alpine AS runtime
# 補上基底映像檔發布後才修正的系統套件
RUN apk upgrade --no-cache
WORKDIR /app

COPY --from=build /src/app.jar ./app.jar

# logback 寫入工作目錄下的 logs/；影片上傳目錄由 APP_VIDEO_UPLOADDIR 指定
RUN mkdir -p /app/logs /data/videos \
 && chown -R 1000:1000 /app/logs /data/videos

USER 1000:1000
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
