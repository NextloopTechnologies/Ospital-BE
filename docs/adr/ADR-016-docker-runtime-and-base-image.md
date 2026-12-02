# ADR-016: Docker runtime for laptops and AWS

| Field | Value |
|---|---|
| Status | Proposed, awaiting review |
| Date | 2 Dec 2026 |
| Related | ADR-004, ADR-014; `docs/architecture/docker-and-hosting.md` |

## 1. What problem were we solving?
The team uses Windows laptops and deploys to Linux servers on AWS. Docker Desktop (a GUI app that runs a hidden Linux machine) and Docker Engine (the Linux service) are different products, and the project must not depend on the wrong one. Phase 1 also needs Ghostscript and a WebP encoder next to Java, which a plain Java image does not have.

## 2. What options did we consider?
- A. Docker Desktop everywhere, including servers (not possible on servers).
- B. Docker Engine on servers and CI; Docker Desktop, Docker Engine in WSL 2, or Rancher/Podman Desktop on laptops (chosen).
- C. No containers; run the JAR on EC2 (rejected in ADR-004; Ghostscript and WebP would be installed by hand on every host).
- D. ECS Fargate from day one (no servers, but new to the team; planned at first extraction, ADR-004).

## 3. Why this one?
Containers are Linux containers in every environment, so the same image runs on a laptop and on EC2. Only the Docker Engine API is required, not a specific desktop product. EC2 plus CodeDeploy is already known to the team (ADR-004). A custom base image makes the Ghostscript and WebP dependencies part of the image instead of the host.

## 4. Disadvantages
- A base image to rebuild monthly and scan.
- Windows laptops need Docker Desktop (licence check) or a WSL 2 engine for Testcontainers and Compose.
- EC2 hosts need patching until a move to Fargate.

## 5. What happens at 10x traffic or data?
Add instances to the Auto Scaling group. When several services exist, move the same images to ECS on Fargate with the same Terraform modules (ADR-004). Heavy PDF or image work moves to queued workers using the same base image.
