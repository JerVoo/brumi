# Build: ../gradlew -p . installDist && docker build -t brumi-server .
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY build/install/brumi-server /app
RUN useradd --system brumi
USER brumi
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["/app/bin/brumi-server"]
