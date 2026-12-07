# Build: ../gradlew -p . installDist && docker build -t ritmo-server .
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY build/install/ritmo-server /app
RUN useradd --system ritmo
USER ritmo
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["/app/bin/ritmo-server"]
