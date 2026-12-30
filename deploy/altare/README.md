# Combined Docker image: Next.js + Spring Boot + Redis

PostgreSQL remains on Neon; no database credentials are baked into the image.
The included GitHub Actions workflow builds and verifies the image before
publishing it to GitHub Container Registry (GHCR).

The container exposes Next.js on port 3000. Browser API calls use the same origin;
Next.js forwards `/api/*` to Spring Boot at `127.0.0.1:8080`. Redis binds to
`127.0.0.1:6379`, has a 128 MiB cache limit, and has persistence disabled.

## Build locally

From the repository root:

```bash
docker build --platform linux/amd64 -t itjob:local .
```

The multi-stage build compiles Next.js and the backend without needing application
credentials. `.dockerignore` excludes local properties, environment files, caches,
and files outside the build inputs. The final image runs as a non-root user.

## Supply runtime variables

```bash
cp deploy/altare/.env.example .env.docker
```

Fill in `.env.docker` with the existing DB, storage, mail and signing-secret values
from your local configuration. This file is gitignored. Keep the signing secrets
stable across deployments; the email verification secret needs at least 32 bytes.

`DB_URL` must have JDBC format: `jdbc:postgresql://HOST/DATABASE?sslmode=require`.
Set `DB_USERNAME` and `DB_PASSWORD` separately. Do not use the crawler's
`postgresql://user:password@host/database` URL directly.

## Run and verify

```bash
docker run --rm --name itjob-local \
  --env-file .env.docker \
  -p 3000:3000 \
  itjob:local
```

Open <http://localhost:3000>. In another terminal:

```bash
docker exec itjob-local node /app/healthcheck.mjs
docker stats --no-stream itjob-local
```

Check login, job browsing, matching, uploads, and email links. A health check tests
the HTTP servers and Redis; it does not send mail or verify storage credentials.

The launcher validates required environment variables, starts Redis and Spring,
then waits up to 120 seconds for the API before starting Next.js. If a service
exits, it stops the other services and exits with a failure status. The hosting
platform can then restart the whole app. Configure Docker's restart policy when
running outside Altare if you want it to restart automatically.

The production profile uses `ddl-auto=validate`: it does not change the existing
database schema. Resolve schema mismatches through the intended migration before
deploying. It also disables SQL logging. Existing local development still uses
the local Spring profile and separate frontend/backend servers.

## Altare settings for the later deployment step

Use **Docker image**, port **3000**, and leave **Start command** empty. Choose an
available region near Neon Singapore. Keep secrets in Altare Variables. Omit
`FRONTEND_URL` to use the platform's `ALTARE_URL`, or set it to the HTTPS origin of
your custom domain. Set `AUTH_COOKIE_SECURE=true` on Altare HTTPS.

`PORT`, or `SERVER_PORT` when `PORT` is absent, can override the public port. The
internal ports 8080 and 6379 are reserved. Only the public port needs exposing.
Redis cache is recreated after restart; the primary data remains in Neon.

## CI: build, verify, and publish

The workflow [.github/workflows/publish-altare.yml](../../.github/workflows/publish-altare.yml)
checks relevant pull requests and pushes to `main`. It can also be started from
**Actions → Build and publish Altare image → Run workflow** after the workflow
exists on the default branch.

The Actions graph has three sequential jobs: **Build → Verify → Publish**. Build
exports one compressed Docker image as an artifact, retained for one day. Verify
and Publish each load that same artifact; Publish never rebuilds the image. Only
Publish receives registry write permission, and it runs after Verify succeeds.

It builds `linux/amd64` and runs [verify-image.py](verify-image.py) using only fake
credentials and a disposable PostgreSQL database on an isolated Docker network.
The checks cover missing configuration, frontend HTML, API proxying, a login/DB
query, Redis health, production schema validation, an alternate public port,
service failure, graceful shutdown, and exclusion of local properties from the
packaged JAR. Test containers, volumes and networks are removed afterwards.

Only successful runs on `main` publish images. Pull requests build and verify but
do not publish. The workflow uses GitHub's `GITHUB_TOKEN` with `packages: write`;
no Neon, storage, mail, or Altare credentials are needed in GitHub Actions.

Published tags for this repository are:

```text
ghcr.io/tranhung-cloud/personalized-it-job-recommendation-system:altare
ghcr.io/tranhung-cloud/personalized-it-job-recommendation-system:<commit-sha>
```

The `altare` tag follows successful releases; commit tags identify exact versions.
Use the version shown in the workflow summary to select an older release when
needed. You can run the same checks locally with Docker installed:

```bash
python3 deploy/altare/verify-image.py itjob:local
```

This check does not access Neon or send mail, and does not validate live storage
credentials. Test actual login, uploads and emails separately before real use.

## CD: let Altare update the image

After pushing these files and obtaining a successful Actions run, create an
Altare **Docker image** app pointing at the `:altare` image above. A newly published
GHCR package is private by default. For a private image, enable **Private registry**
and enter your GitHub username and a personal access token (classic) with
`read:packages` and access to this package. The workflow's temporary `GITHUB_TOKEN`
is not the token to enter into Altare.

Start with a manual **Redeploy**. Once verified, optionally enable **Update
automatically**: Altare checks the image tag every 15 minutes and redeploys when
it changes. There is downtime while the new image is unpacked. Application secrets
stay in Altare Variables; the image registry token is configured separately.

References: [Altare Docker Apps](https://docs.altare.gg/apps/docker),
[Docker multi-stage builds](https://docs.docker.com/build/building/multi-stage/),
[Next.js standalone output](https://nextjs.org/docs/app/api-reference/config/next-config-js/output),
[GitHub Container registry](https://docs.github.com/en/packages/working-with-a-github-packages-registry/working-with-the-container-registry).
