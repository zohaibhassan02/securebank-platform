# syntax=docker/dockerfile:1
# Build context is the REPO ROOT (so the parent pom + Maven wrapper resolve):
#   docker build -f services/transaction-service/Dockerfile -t securebank/transaction-service .

# ---- build (layered Spring Boot jar) ----
FROM eclipse-temurin:17-jdk AS builder
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
COPY services/transaction-service/pom.xml services/transaction-service/pom.xml
COPY services/transaction-service/src services/transaction-service/src
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -q -B -f services/transaction-service/pom.xml -DskipTests clean package
RUN java -Djarmode=layertools -jar services/transaction-service/target/*.jar extract --destination /workspace/extracted

# ---- runtime (JRE, non-root, layered copy for cache-friendliness) ----
FROM eclipse-temurin:17-jre-jammy AS runtime
WORKDIR /app
# Patch OS packages (e.g. libssl3) beyond what the base image ships, to clear OS-level CVEs.
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
RUN groupadd --system --gid 1000 spring && useradd --system --uid 1000 --gid 1000 --home-dir /app spring
COPY --from=builder /workspace/extracted/dependencies/ ./
COPY --from=builder /workspace/extracted/spring-boot-loader/ ./
COPY --from=builder /workspace/extracted/snapshot-dependencies/ ./
COPY --from=builder /workspace/extracted/application/ ./
USER 1000
EXPOSE 9200
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
