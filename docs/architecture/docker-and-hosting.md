# Docker on laptops and on AWS

Status: proposed (2 Dec 2026), see ADR-016. Builds on ADR-004 (Terraform, Docker images, CodeDeploy blue-green on EC2).

## 1. Docker Desktop, Docker Engine, and what runs where

| Name | What it is | Used for |
|---|---|---|
| **Docker Engine** | The background service (daemon) plus the `docker` command. Linux only. No screen, no GUI. | **Servers**: EC2 with Amazon Linux 2023, CI runners |
| **Docker Desktop** | A desktop app (GUI) that starts a hidden Linux machine (WSL 2 on Windows) and runs Docker Engine inside it, plus extras. There is also a Linux edition, which is only meant for developer desktops. | **Developer laptops** on Windows or macOS |
| Windows containers | Containers of Windows programs | **Not used.** Our containers are Linux containers everywhere |

The key point: on a Windows laptop Docker Desktop is just a way to get a Linux Docker Engine. The image you build or run there is the same Linux image that runs on EC2. Nothing in the project depends on Docker Desktop; it depends only on a Docker Engine API being reachable. Docker Desktop's licence needs a paid plan for larger companies (check the current terms for your company size).

Options for a Windows laptop, all giving the same result:
1. Docker Desktop with the WSL 2 backend (simplest; GUI optional).
2. Docker Engine installed inside a WSL 2 Ubuntu, no Desktop app (free, a bit more set-up; Testcontainers must be pointed at it with `DOCKER_HOST`).
3. Rancher Desktop or Podman Desktop (free alternatives).

Servers never run Docker Desktop.

## 2. Is EC2 enough for Phase 1?

Yes. Phase 1 is one Spring Boot service, a Postgres database and an S3 bucket. The database and S3 are managed AWS services, not containers, so the only container on the server is the application.

| Need | Phase 1 answer |
|---|---|
| Run the container | EC2 (Amazon Linux 2023) with Docker Engine installed by the launch template, 2 instances minimum in production behind an ALB |
| Zero-downtime releases | CodeDeploy blue-green (ADR-004) |
| Where images live | Amazon ECR in Mumbai |
| Database | RDS PostgreSQL, never a container in staging or production |
| Config and secrets | Environment variables from Secrets Manager and SSM Parameter Store |
| Logs | Container logs to CloudWatch (180-day retention requirement) |
| Growth path | The same image moves to ECS (EC2 or Fargate) at the first service extraction, with no rebuild |

## 3. The maintainable layout

1. **One image per service, built once.** CI builds the image from the commit, tags it with the git SHA and pushes it to ECR. The same image is promoted from dev to staging to production. Servers never build anything.
2. **Custom base image, app layers on top.** We keep Ghostscript (decision Q13) and a WebP encoder in a small base image built from a short Dockerfile (Temurin 25 JRE, `ghostscript`, `webp`), published to ECR and rebuilt monthly for OS patches. The application image is built on it with Jib, so CI needs no Docker daemon to build the app (ADR-004 keeps Jib). If we later drop Ghostscript, the base image becomes a plain Temurin image.
3. **Immutable hosts.** The launch template installs Docker Engine and the CodeDeploy agent. Nobody edits servers by hand; changes are made in Terraform and a new instance replaces the old one. Access is through SSM Session Manager.
4. **Deploy hooks** (CodeDeploy `appspec.yml` replaces the PoC's `start.sh`): stop the old container, log in to ECR and pull the SHA tag, start the new one with `--restart unless-stopped`, the CloudWatch log driver and environment from Secrets Manager, then validate `GET /actuator/health` before traffic shifts.
5. **Container settings:** run as a non-root user, set memory with `-XX:MaxRAMPercentage=75`, add a health check, no secrets in the image.
6. **Database changes** run as their own pipeline step before the new version starts (Flyway), not at application start in production.

Laptop layout: `docker-compose.yml` starts Postgres 16 and LocalStack (fake S3). You run the application from the IDE or `./gradlew bootRun`, or the built image if you want to test it as deployed. Integration tests use Testcontainers, which also needs a Docker Engine.

## 4. What this costs us

- A custom base image is one more thing to patch (monthly rebuild, scanned by ECR).
- EC2 hosts need OS patching (Systems Manager Patch Manager, ADR-004) until we move to Fargate.
- Two or three EC2 instances stay on even when idle.
