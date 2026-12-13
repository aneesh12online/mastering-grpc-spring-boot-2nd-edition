# Build from the repo root:  docker build -f deploy/Dockerfile -t product-service .
# Stage 1 builds the Spring Boot jar with the Maven wrapper; stage 2 is a JRE 21
# image that runs as a non-root user and exposes gRPC (9090) and HTTP (8080).
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN chmod +x mvnw && ./mvnw -B -q -pl product-service -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --home /app app
WORKDIR /app
COPY --from=build /src/product-service/target/product-service-1.0.0-SNAPSHOT.jar app.jar
USER app
EXPOSE 9090 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
