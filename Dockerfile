# Сборка: JDK + Maven Wrapper. Зависимости качаются отдельным слоем и кешируются, пока не меняется pom.xml.
FROM eclipse-temurin:25.0.5.1_2-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY --chmod=755 mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline
COPY src src
RUN ./mvnw -B -q package -DskipTests

# Запуск: только JRE и собранный jar, процесс не от root.
FROM eclipse-temurin:25.0.5.1_2-jre
# curl нужен healthcheck в compose.yaml: в образе JRE нет ни curl, ни wget
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/target/students.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
