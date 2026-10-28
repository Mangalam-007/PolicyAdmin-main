FROM node:22-bookworm-slim AS frontend
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend
WORKDIR /build/backend
COPY backend/pom.xml ./
RUN mvn -B dependency:go-offline
COPY backend/src/main/ ./src/main/
COPY --from=frontend /build/frontend/dist/ ./src/main/resources/static/
RUN mvn -B -Dmaven.test.skip=true package
RUN mkdir /build/unpacked && cd /build/unpacked \
    && jar -xf /build/backend/target/profilenexus-backend-0.1.0.jar

# A JDK is intentional: H2 compiles the append-only audit trigger at startup.
FROM eclipse-temurin:21-jdk-jammy AS runtime
WORKDIR /app
RUN groupadd --system policyapp && useradd --system --gid policyapp --home-dir /app policyapp
COPY --from=backend --chown=policyapp:policyapp /build/unpacked/BOOT-INF/classes/ /app/classes/
COPY --from=backend --chown=policyapp:policyapp /build/unpacked/BOOT-INF/lib/ /app/lib/
USER policyapp
ENV SPRING_PROFILES_ACTIVE=demo
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
# Expose dependency jars on the normal classpath so H2's Java compiler can find its API.
ENTRYPOINT ["java", "-cp", "/app/classes:/app/lib/*", "com.profilenexus.ProfileNexusApplication"]
