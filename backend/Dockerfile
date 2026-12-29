FROM eclipse-temurin:17-jdk AS build
WORKDIR /app
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN sh gradlew --no-daemon dependencies --configuration runtimeClasspath > /dev/null
COPY src src
RUN sh gradlew --no-daemon bootJar

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --system --no-create-home callback
COPY --from=build /app/build/libs/*-SNAPSHOT.jar app.jar
USER callback
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
