# Release process

Status: interim manual process until the AWS pipeline exists (ADR-020). The steps are the pipeline stages done by hand, so automating them later changes who runs them, not what is run.

## Stages and today's manual version

| # | Stage | Pipeline (target) | Manual today |
|---|---|---|---|
| 1 | Check | GitHub Actions on the pull request: build, tests, Spotless, Spectral | Same; merge only with a green check and one review |
| 2 | Build | CodeBuild: test on the merge commit, Jib image tagged by git SHA to ECR | On a clean checkout of the merge commit: `cd backend && ./gradlew build jibDockerBuild`; tag the image with the commit SHA |
| 3 | Publish | Push to ECR (Mumbai) | `docker push <registry>/ospital-api:<sha>` once a registry exists; before that, keep the image on the release machine |
| 4 | Migrate | CodeBuild in the VPC runs Flyway as its own step | Take a database snapshot, then apply the new `V*.sql` files with the Flyway command line against the target database (from a machine that can reach it). Never rely on the application applying them at start-up by accident |
| 5 | Deploy staging | CodeDeploy blue-green | Start the new container next to the old one, switch the load balancer, keep the old one for rollback |
| 6 | Smoke test | CodeBuild runs health, login, replay subset | `GET /actuator/health`, log in, run `node test/golden/record.mjs` subset or the golden replay |
| 7 | Approval | CodePipeline manual approval | Product lead or BE lead writes "approved" on the release pull request or ticket |
| 8 | Deploy production | CodeDeploy blue-green, automatic rollback on failed health checks | Same as stage 5; roll back by switching the load balancer back |

## Rules
- Flyway runs at application start-up locally and in tests. Once the Migrate stage exists, set `SPRING_FLYWAY_ENABLED=false` in staging and production so migration is its own reviewed step and a failed migration never leaves a half-started instance. (Not yet configured.)
- Database changes are Flyway files only, and forward-only. A release that needs a destructive change is split in two releases (add, then remove).
- One artifact per release: the image tagged with the git SHA. The same image goes to staging and production; configuration comes from the environment (`docs/configuration.md`).
- Every release has a record: SHA, date, who approved, what migrations ran. Until the pipeline exists, keep it in the release pull request description.
- Roll back by redeploying the previous image. Do not roll back a migration; fix forward.
- Release notes go in the release pull request (planned: `docs/release-notes/`).

## To fill in when AWS exists
Account and region, ECR repository, CodePipeline name, approver, rollback alarms, runbook links.
