# syntax=docker/dockerfile:1

# Compile with the Java 21 JDK on Alpine.
FROM eclipse-temurin:21-jdk-alpine AS build

# Keep the Maven project and its build output in one directory.
WORKDIR /workspace
RUN apk add --no-cache git

# Use the repository's Maven Wrapper configuration and project descriptor.
COPY springboot_app/app/.mvn/ .mvn/
COPY springboot_app/app/pom.xml ./

# Make the wrapper executable inside Linux. Git enforces LF for mvnw.
COPY --chmod=0755 springboot_app/app/mvnw ./

# Include the application and test sources for Maven packaging.
COPY springboot_app/app/src/ src/

# Read the revision from this build's repository, never a runtime checkout.
# Git and repository contents stay in the build stage; only these two values ship.
RUN --mount=type=bind,target=/source,readonly <<'SH'
set -eu
git -c safe.directory=/source -C /source rev-parse --verify HEAD > /workspace/deployed-commit.txt
build_status=$(GIT_OPTIONAL_LOCKS=0 git -c safe.directory=/source -C /source status --porcelain --untracked-files=normal -- springboot_app/app/.mvn springboot_app/app/mvnw springboot_app/app/pom.xml springboot_app/app/src springboot_app/app/Dockerfile springboot_app/app/Dockerfile.dockerignore scripts/database/backup.sh)
if [ -z "$build_status" ]; then
    echo clean > /workspace/build-state.txt
else
    echo dirty > /workspace/build-state.txt
fi
SH

# Reuse wrapper and dependency downloads across builds. Run tests separately.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp -DskipTests package

# Run the packaged application with a Java 21 JRE on Alpine.
FROM eclipse-temurin:21-jre-alpine

# Install curl for health checks and assign fixed IDs to the runtime account.
RUN apk add --no-cache curl bash coreutils util-linux tzdata postgresql18-client su-exec \
    && pg_dump --version | grep -q ' 18\.' \
    && addgroup -g 10001 spring \
    && adduser -D -H -u 10001 -G spring spring

# Use a fixed working directory for the packaged application.
WORKDIR /app

# Select the executable JAR by its current Maven artifact ID and version.
# Keep the JAR owned by root so the runtime account cannot modify it.
COPY --from=build /workspace/target/app-0.0.1-SNAPSHOT.jar /app/app.jar
COPY --from=build /workspace/deployed-commit.txt /workspace/build-state.txt /app/
COPY --chmod=0755 scripts/database/backup.sh /app/backup.sh

# The entrypoint initializes the host backup directory, then drops to UID 10001.
# Java and scheduled exports continue to run as the existing unprivileged account.

# Declare the container port configured in application.properties.
EXPOSE 8081

# Provide a health probe for direct Docker runs. Compose supplies its own check.
HEALTHCHECK --interval=10s --timeout=5s --start-period=30s --retries=10 \
    CMD ["curl", "--fail", "--silent", "--show-error", "http://localhost:8081/actuator/health"]

# Launch Java directly so it receives Docker's stop signal.
ENTRYPOINT ["/bin/bash", "/app/backup.sh", "start"]
