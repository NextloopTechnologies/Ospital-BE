# ADR-019: Infrastructure as code starts with the first real environment

| Field | Value |
|---|---|
| Status | Accepted (4 Dec 2026) |
| Date | 3 Dec 2026 |
| Related | ADR-004, ADR-016, ADR-020 |

## 1. What problem were we solving?
The plan listed Terraform for dev, staging and prod in Stage 2. There is no AWS account, no environments and no deployment pipeline yet, so Terraform written now could not be applied or tested, and it would carry guesses about networking, naming and sizing.

## 2. Decision
- Do not write Terraform yet. The Java service must build, test and run without AWS: it does (local Postgres from `backend/compose.yaml`, Testcontainers in tests, no AWS SDK in the code, no AWS step in CI).
- CI builds, tests and lints only. The image is built locally with Jib; pushing it to ECR and deploying are added when an AWS account exists.
- When the first environment is created, start Terraform at once for that environment (network, RDS, S3, ECR, EC2 or ECS, IAM roles for the instance), then repeat for the others. Until then, record decisions in ADRs and a short environments checklist, not in code that cannot run.
- Trigger to revisit: an AWS account and a named person who can apply changes.

## 3. Options considered
- A. Terraform now, unapplied: rejected, untestable and likely to be rewritten.
- B. Manual console setup for the first environment, Terraform later: rejected for staging and prod because drift starts on day one; acceptable for a throwaway sandbox.
- C. Defer until the first environment, then Terraform from the start (chosen).

## 4. Disadvantages
- The stage 2 goal "empty service deploys to three environments" moves to the stage in which AWS exists.
- Deployment knowledge is not exercised early.

## 5. What happens at 10x?
Nothing changes in the application. IaC is what lets a second region or more environments be created repeatably, which is why it starts with the first environment rather than later.

## 6. Confirmed 4 Dec 2026
The question raised by ADR-020 (write Terraform and buildspec files early, validate offline) was answered: no. Terraform and the CodeBuild files are written when the AWS account exists. The pipeline design stays in ADR-020 and `docs/release.md`.
