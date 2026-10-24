FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle gradle
RUN ./gradlew --no-daemon dependencies > /dev/null 2>&1 || true
COPY src src
RUN ./gradlew --no-daemon installDist -x test

FROM eclipse-temurin:17-jre
RUN useradd --system --create-home overtime
WORKDIR /app
COPY --from=build /src/build/install/overtime-server ./
USER overtime
ENV OVERTIME_PORT=8080
EXPOSE 8080
ENTRYPOINT ["bin/overtime-server"]
