# ADR-020: CI/CD tooling: GitHub Actions for pull requests, AWS CodePipeline + CodeBuild + CodeDeploy for releases

| Field | Value |
|---|---|
| Status | Accepted (4 Dec 2026; replaces the 3 Dec version, which wrongly dropped CodePipeline) |
| Date | 4 Dec 2026 |
| Related | ADR-004 (Terraform, Docker, CodeDeploy blue-green on EC2), ADR-016, ADR-019; migration guide, Stage 2 pipeline |

## 1. What problem were we solving?
We need two different things, and they have different requirements:
1. **Pull request checks**: fast feedback on every change, before merge.
2. **Release pipeline**: take a merged commit to staging and production on AWS with database migration, smoke test, approval, zero downtime and rollback.

Releases are manual today. AWS is the destination (ADR-004) whether or not the account exists yet, so the choice is made for the AWS target and the manual process is built to match it.

## 2. Requirements that decide it
Taken from ADR-004, the migration guide and the architecture guide.

| # | Requirement | Source |
|---|---|---|
| R1 | Release every 15 days with no downtime: blue-green with health checks and automatic rollback | NFR-01 (99.9%), ADR-004 |
| R2 | Same pipeline stages as the migration guide: build, unit and module tests, contract check, Jib image to ECR, **Flyway migrate as its own step**, blue-green to staging, smoke test, **manual approval**, blue-green to prod | Migration guide, Stage 2 |
| R3 | The production database sits in a private subnet. Something inside the VPC must run Flyway and the smoke test | ADR-004 (RDS Multi-AZ in prod) |
| R4 | Changes only through reviewed records, with proof of who approved and deployed what (ISO 27001 change management) | ADR-004 |
| R5 | Indian regions only for data and artifacts; environments rebuildable from code within 4 hours | NFR-04, ADR-004 |
| R6 | No long-lived cloud keys in a CI system; no secrets in code; dependency and container scans must pass | Architecture guide |
| R7 | One backend developer runs it; the team already knows CodePipeline, CodeDeploy and EC2 | ADR-004 |
| R8 | Source is on GitHub; pull request checks must show on the pull request | Repository |
| R9 | Testcontainers needs Docker during tests | Our tests |
| R10 | Works before an AWS account exists (pull request checks) | Today |

## 3. Options

| | A. GitHub Actions for everything | B. Jenkins | C. AWS only (CodePipeline + CodeBuild + CodeDeploy) | **D. Split: Actions for pull requests, AWS for releases** |
|---|---|---|---|---|
| R1 blue-green, rollback | Calls CodeDeploy anyway | Calls CodeDeploy anyway | Native | Native (CodeDeploy) |
| R2 stages, manual approval | Environment reviewers (check what the GitHub plan allows) | Plugin | Native approval action, SNS notice, IAM-controlled | Native approval action |
| R3 reach private RDS | Hosted runners cannot; needs self-hosted runners in the VPC to maintain | Agent in the VPC to maintain | CodeBuild runs in the VPC | CodeBuild runs in the VPC |
| R4 audit of release and approval | Two audit trails (GitHub and AWS) | Server logs we must protect | CloudTrail records every pipeline action and approval | CloudTrail |
| R5 region and rebuild | Runners outside India unless self-hosted | Server must itself be rebuilt | In-region; pipeline defined in Terraform | In-region for releases; pull request builds hold no patient data |
| R6 no long-lived keys | OIDC role works | Stored keys or instance role to manage | IAM roles, nothing stored | IAM roles; Actions needs no AWS access at all |
| R7 team knowledge, effort | New to the team | Server to run | Known | Known for releases; Actions for pull requests is one YAML file |
| R8 pull request checks | Native | Plugin | Weak (status must be wired back) | Native |
| R9 Docker for tests | Yes | Needs agent setup | CodeBuild privileged mode | Yes (Actions) |
| R10 works today | Yes | After hosting it | No | Yes for pull request checks |
| Main drawback | Self-hosted runners to run for private DB access | A server to patch for one developer | Pull request experience is poor | Two tools |

## 4. Decision
**Option D.**
- **Pull request checks: GitHub Actions** (`.github/workflows/backend-ci.yml`, already in place): compile, Spotless, unit and integration tests on Testcontainers, Modulith and ArchUnit, golden replay, Spectral. Required status checks on `staging` and `master`. Later also dependency scan. It needs no AWS access and works today.
- **Release pipeline: AWS CodePipeline + CodeBuild + CodeDeploy**, defined in Terraform (ADR-004), triggered by a merge to `staging` (to staging) and by promotion (to production). It follows the migration guide stages exactly:

  | Stage | Runs in | What |
  |---|---|---|
  | Source | CodePipeline (GitHub connection) | merge commit |
  | Build | CodeBuild | test again on the merge commit, Jib builds the image tagged with the git SHA, push to ECR (Mumbai), dependency and image scan |
  | Migrate | CodeBuild inside the VPC | Flyway migrate with database credentials from Secrets Manager, as its own step |
  | Deploy staging | CodeDeploy blue-green (EC2 Auto Scaling group behind an ALB) | health check on `/actuator/health` |
  | Smoke test | CodeBuild inside the VPC | health, login, a few golden-replay calls |
  | Approval | CodePipeline manual approval | product lead or BE lead; recorded in CloudTrail |
  | Migrate and deploy prod | as above | automatic rollback on failed health checks or alarms |

- **Jenkins is not used.** It would put a server, plugins and credentials to patch on a one-developer team (R7) and gives nothing that D lacks.
- **Why not Actions for the release too (option A):** it would need self-hosted runners in our VPC just to run Flyway (R3), a second audit trail beside CloudTrail (R4), and a stage-for-stage rebuild of what CodePipeline provides natively and the team already knows (R7).
- **Why not CodeBuild for pull requests too (option C):** it works, but checks on the pull request are clumsier, and it cannot run before the AWS account exists (R10).
- **Until AWS exists:** pull request checks run on Actions; releases are manual but follow the same stages (see `docs/release.md`), using the same artifact (the image tagged by SHA), the same Flyway step and the same health check, so moving to the pipeline automates a known procedure instead of changing it.

## 5. Disadvantages
- Two systems to learn and to keep consistent: the Gradle commands must be the same in `backend-ci.yml` and the CodeBuild buildspec. Mitigation: both call `./gradlew build`; no logic lives only in a pipeline file.
- Tests run twice (pull request and merge commit). Accepted: a few minutes, and the merge commit is what ships.
- GitHub-hosted runners are outside India. They see only code and synthetic test data, never patient data or AWS credentials. If this is not acceptable to the auditor, use a self-hosted runner in Mumbai; the workflow does not change.
- CodePipeline has fewer ready-made actions than GitHub Actions; unusual steps are written as CodeBuild commands.
- Unverified until we try them: whether CodeBuild can build the Jib image without privileged mode (Jib needs no Docker daemon), and what the GitHub plan allows for protected environments (not used in this design).

## 6. What happens at 10x?
More services: one pipeline per service from the same Terraform module (ADR-004), or reusable workflows for pull request checks. ECS Fargate (ADR-004's next step) changes only the deploy action (CodeDeploy for ECS); Source, Build and Migrate stay. Heavier test stages (k6, ZAP in Stage 5) run as extra CodeBuild stages.

## 7. Answers recorded on 4 Dec 2026
1. The PoC is released with CodePipeline, so the release side of this ADR continues what exists. When the pipeline is rebuilt for the Java service, reuse the PoC's connection to GitHub and its approval and notification settings where possible (to inspect when AWS access is available).
2. The approver in the Approval stage is the **Product Lead**.
3. Terraform and CodeBuild files are **not** written now. They cannot be applied or tested without an account, and they would likely be rewritten. They are written when the AWS account exists (ADR-019 stands). Until then the design lives in this ADR and `docs/release.md`, and releases follow the manual process there.
