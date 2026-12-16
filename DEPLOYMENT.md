# SpeedLink URL Shortener — CI/CD & Live Cloud Deployment Guide

## 1. Automated CI/CD (GitHub Actions)

Workflow file: `.github/workflows/ci-cd.yml`

On every `push` or `pull_request` to `main`:
1. **`test-and-build`**: Sets up JDK 21, runs all 22 JUnit 5 + Mockito + MockMvc tests (`./mvnw test`), packages the Spring Boot JAR, and archives Surefire reports.
2. **`docker-ghcr`** *(on push to `main`)*: Builds the multi-stage Docker image and pushes it to GitHub Container Registry (`ghcr.io/vanshgour/url-shortener:latest`).
3. **`deploy-cloud`** *(on push to `main`)*: Triggers Render re-deployment when `RENDER_DEPLOY_HOOK_URL` is configured in GitHub Repository Secrets.

---

## 2. One-Click Cloud Deployment on Render (`render.yaml`)

This repository includes a `render.yaml` Blueprint that provisions:
- **Web Service (`speedlink-url-shortener`)**: Built from `Dockerfile`, health-checked at `/actuator/health`
- **Managed PostgreSQL (`speedlink-db`)**
- **Managed Redis / Key Value (`speedlink-redis`)**

### Steps to Go Live
1. Go to [Render Dashboard](https://dashboard.render.com/) -> **New +** -> **Blueprint**.
2. Connect repository `VanshGour/url-shortener` and select branch `main`.
3. When prompted for `APP_BASE_URL`, enter your assigned Render URL (for example `https://speedlink-url-shortener.onrender.com`), or update it right after initial provisioning.
4. Once deployed, verify live endpoints:
   - Health: `GET /actuator/health`
   - Swagger UI: `/swagger-ui.html`
   - Metrics: `/actuator/prometheus`
5. *(Optional)* Copy the **Deploy Hook URL** from Render -> Service **Settings** -> **Deploy Hook**, and add it as GitHub Secret `RENDER_DEPLOY_HOOK_URL` so CI pushes trigger live deploys automatically.
