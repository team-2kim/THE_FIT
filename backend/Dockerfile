# Build Stage
FROM eclipse-temurin:21-jdk AS build

WORKDIR /app

COPY backend/ ./backend/
COPY frontend/public/images/ ./frontend/public/images/

WORKDIR /app/backend

RUN chmod +x mvnw \
    && ./mvnw -B -DskipTests package

# Runtime Stage
FROM eclipse-temurin:21-jre

WORKDIR /app

RUN groupadd --system appuser \
    && useradd --system --gid appuser appuser \
    && mkdir -p /app/uploads/member-images \
    && chown -R appuser:appuser /app/uploads

COPY --from=build --chown=appuser:appuser \
    /app/backend/target/theFit-0.0.1-SNAPSHOT.jar \
    app.jar

USER appuser

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]