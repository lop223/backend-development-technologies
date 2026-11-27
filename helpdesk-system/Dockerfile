FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace

COPY . .
RUN mvn -B -ntp -pl helpdesk-system -am package -Dmaven.test.skip=true

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /workspace/helpdesk-system/target/helpdesk-system-0.0.1-SNAPSHOT.jar app.jar
RUN mkdir -p /app/reports && chown -R 10001:10001 /app/reports

USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]