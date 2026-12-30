# syntax=docker/dockerfile:1
FROM node:24-bookworm-slim AS frontend-build
WORKDIR /build/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY frontend/ ./
ENV NEXT_PUBLIC_API_URL="" \
    BACKEND_INTERNAL_URL=http://127.0.0.1:8080 \
    NEXT_TELEMETRY_DISABLED=1
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS backend-build
WORKDIR /build/backend
COPY backend/pom.xml ./
COPY backend/src/main/ ./src/main/
RUN --mount=type=cache,target=/root/.m2 mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-noble AS runtime
RUN apt-get update \
    && apt-get install -y --no-install-recommends redis-server libstdc++6 \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --gid 10001 app \
    && useradd --uid 10001 --gid app --create-home app
COPY --from=frontend-build /usr/local/bin/node /usr/local/bin/node
WORKDIR /app
COPY --from=backend-build --chown=app:app /build/backend/target/backend-0.0.1-SNAPSHOT.jar ./backend.jar
COPY --from=frontend-build --chown=app:app /build/frontend/.next/standalone/ ./frontend/
COPY --from=frontend-build --chown=app:app /build/frontend/.next/static/ ./frontend/.next/static/
COPY --from=frontend-build --chown=app:app /build/frontend/public/ ./frontend/public/
COPY --chown=app:app deploy/altare/start.mjs deploy/altare/healthcheck.mjs ./
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    SPRING_PROFILES_ACTIVE=production \
    JAVA_TOOL_OPTIONS="-Xms128m -Xmx1536m" \
    NODE_OPTIONS="--max-old-space-size=768"
USER app
EXPOSE 3000
HEALTHCHECK --interval=30s --timeout=10s --start-period=120s --retries=3 \
    CMD ["node", "/app/healthcheck.mjs"]
CMD ["node", "/app/start.mjs"]
