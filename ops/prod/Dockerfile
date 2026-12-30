# Production immutable runtime image for LatestEventSchool (M08-T03 GHCR CD).
# Pinned official Eclipse Temurin 21 JRE (Ubuntu Noble, linux/amd64) matching ops/toolchains.json.
# Contains ONLY reviewed build outputs (backend JAR + static frontend bundle); NEVER secrets.
FROM eclipse-temurin@sha256:c862c5db428391582017756c09c9940070d33932830a4f6cc37ac2785077b52e

ARG APP_VERSION=dev
ARG GIT_COMMIT=unknown
ARG BUILD_TIME=unknown

LABEL org.opencontainers.image.source="https://github.com/hungtintran89-code/LastestEventSchool" \
      org.opencontainers.image.title="LatestEventSchool" \
      org.opencontainers.image.description="SGU public announcements aggregator (Spring Boot 4 + static React bundle)" \
      org.opencontainers.image.version="${APP_VERSION}" \
      org.opencontainers.image.revision="${GIT_COMMIT}" \
      org.opencontainers.image.created="${BUILD_TIME}"

WORKDIR /app
COPY --chown=1000:1000 --chmod=0444 latesteventschool-backend.jar /app/backend.jar
COPY --chown=1000:1000 frontend-dist /app/frontend-dist
COPY --chown=1000:1000 --chmod=0444 release-meta.json /app/release-meta.json

USER 1000:1000
EXPOSE 8080

ENTRYPOINT ["java", "-Xms128m", "-Xmx384m", "-XX:+UseSerialGC", "-jar", "/app/backend.jar", "--spring.profiles.active=prod,data"]
