# GraphHopper for curvy routes (issue #4). The jar comes from Maven Central; osmium merges the country
# extracts that Valhalla also uses into one file, because GraphHopper reads a single extract.
FROM eclipse-temurin:21-jre
ARG GH_VERSION=11.1
RUN apt-get update && apt-get install -y --no-install-recommends osmium-tool && rm -rf /var/lib/apt/lists/*
ADD https://repo1.maven.org/maven2/com/graphhopper/graphhopper-web/${GH_VERSION}/graphhopper-web-${GH_VERSION}.jar /app/graphhopper.jar
COPY config.yml curvy.json entrypoint.sh /app/
RUN chmod +x /app/entrypoint.sh
EXPOSE 8989
ENTRYPOINT ["/app/entrypoint.sh"]
