# Сборка: JDK + Maven Wrapper. Зависимости качаются отдельным слоем и кешируются, пока не меняется pom.xml.
FROM eclipse-temurin:25.0.5.1_2-jdk AS build
WORKDIR /src
COPY .mvn .mvn
ARG MODULE
COPY --chmod=755 mvnw pom.xml ./
COPY students/pom.xml students/pom.xml
COPY reports/pom.xml reports/pom.xml
COPY gateway/pom.xml gateway/pom.xml
RUN ./mvnw -B -q -pl "${MODULE}" -am dependency:go-offline
COPY "${MODULE}/src" "${MODULE}/src"
RUN ./mvnw -B -q -pl "${MODULE}" -am package -Dmaven.test.skip=true

# Запуск: только JRE и собранный jar, процесс не от root.
FROM eclipse-temurin:25.0.5.1_2-jre
ARG MODULE
# curl нужен healthcheck в compose.yaml: в образе JRE нет ни curl, ни wget
RUN apt-get update \
 && apt-get install -y --no-install-recommends curl \
 && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /src/${MODULE}/target/${MODULE}.jar app.jar
USER 10001
ENTRYPOINT ["java", "-jar", "app.jar"]
