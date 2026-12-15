FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
# The cache keeps downloaded libraries between builds. Tests run in CI, because they need Docker.
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/* \
    && useradd --system app
COPY --from=build /app/target/orchestrator.jar app.jar
# "rules" is the /rules folder of the project. docker-compose.yml passes it in.
COPY --from=rules rules.yaml fields.yaml /app/rules/
ENV RULES_FOLDER=/app/rules
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
