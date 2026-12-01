# Appointment Scheduler API (backend)

Spring Boot 3.5 resource server for the Keyloop unified service scheduler.

```bash
# From repository root
docker compose up -d
./gradlew bootRun          # Unix: uses root wrapper → backend/
# Windows: gradlew.bat bootRun

./gradlew test
```

Optional JWT (issuer in [`../authorization-server`](../authorization-server/README.md)):

```bash
docker compose --profile keycloak up -d   # or: docker compose -f authorization-server/docker-compose.yml up -d
$env:SPRING_PROFILES_ACTIVE="keycloak"
../gradlew bootRun
```

Full API walkthrough: [../README.md](../README.md) and [../specs/001-unified-service-scheduler/quickstart.md](../specs/001-unified-service-scheduler/quickstart.md).