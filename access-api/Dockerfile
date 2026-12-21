# Build e execução da access-api (F7). Construído pelo docker-compose.yml da raiz.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 academia
WORKDIR /app
COPY --from=build /app/target/access-api-*.jar app.jar
USER academia
EXPOSE 8180
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
