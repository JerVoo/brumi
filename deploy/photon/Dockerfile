FROM eclipse-temurin:21-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl zstd && rm -rf /var/lib/apt/lists/*
COPY entrypoint.sh /entrypoint.sh
RUN chmod +x /entrypoint.sh
WORKDIR /photon
EXPOSE 2322
ENTRYPOINT ["/entrypoint.sh"]
