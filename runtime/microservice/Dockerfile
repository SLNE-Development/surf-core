# syntax=docker/dockerfile:1
#
# The surf-core microservice image. Written by hand (not by generateMicroserviceDockerfile): the
# image packs the jar that Gradle already built and verified (verifyReleaseJar) instead of running
# its own Gradle build, so the image holds the same bytes as the release jar.
#
# Build context: runtime/microservice/build/docker-context, filled by
#   ./gradlew :surf-core-microservice:prepareMicroserviceImageContext
#   docker build -f runtime/microservice/Dockerfile runtime/microservice/build/docker-context
# It contains app.jar and main.go (the source of the microservicectl command client).
#
# Base images are pinned by digest; raise tag and digest together
# (docker buildx imagetools inspect <image>:<tag>).

# Stage 1: compile the native microservicectl command client.
FROM golang:1.26-alpine@sha256:ecb67f987aa1a57794c91d19ade7ae0209f2f0f5496aaef9e6ae85ddf92d02ab AS command-client-build
WORKDIR /src
COPY main.go /src/main.go
RUN mkdir -p /out \
    && CGO_ENABLED=0 go build \
        -buildvcs=false \
        -trimpath \
        -ldflags='-s -w' \
        -o /out/microservicectl \
        /src/main.go

# Stage 2: assemble the runtime image.
FROM eclipse-temurin:25-jre@sha256:9d77fb5aea608a432ba5d27f56955e785b8f7f2f646672f702d1c662d4de556c

# Run the application as an unprivileged user that owns /app.
RUN groupadd --system --gid 10001 app \
    && useradd --system \
        --uid 10001 \
        --gid app \
        --home-dir /app \
        --create-home \
        app

# Install the application JAR and the command client.
WORKDIR /app
COPY --chown=app:app app.jar /app/app.jar
COPY --from=command-client-build /out/microservicectl /usr/local/bin/microservicectl

# Additional JVM flags. The entrypoint always applies:
#   -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError
ENV JAVA_OPTS=""

# Unix socket used by microservicectl to reach the running application.
ENV SURF_MICROSERVICE_COMMAND_SOCKET=/app/run/microservice.sock

# `microservicectl health` runs every registered health check of the microservice and exits
# non-zero when one is unhealthy or the application is not reachable yet.
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
    CMD ["microservicectl", "health"]

# Start the application; arguments passed to the container are forwarded to it.
USER app
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError $JAVA_OPTS -jar /app/app.jar \"$@\"", "--"]
