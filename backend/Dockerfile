# Build stage: compiles the Spring Boot jar (tests need Docker, so they are skipped here).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# Maven Central rate-limits shared build IPs (HTTP 429), so download from Google's mirror instead.
COPY settings.xml /root/.m2/settings.xml
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

# Runtime stage: small JRE image.
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/target/iam-platform-*.jar app.jar

# Tuned for small free-tier containers (about 512 MB RAM).
ENV JAVA_OPTS="-XX:MaxRAMPercentage=70 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"

# Render (and most hosts) pass the port to listen on in $PORT.
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Dserver.port=${PORT:-8080} -jar app.jar"]
