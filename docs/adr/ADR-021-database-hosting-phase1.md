# ADR-021: Where PostgreSQL runs in Phase 1

| Field | Value |
|---|---|
| Status | Accepted 4 Dec 2026: RDS PostgreSQL in Mumbai, as in ADR-003; configuration in section 7 accepted, with single-AZ first and Multi-AZ after a few onboardings |
| Date | 4 Dec 2026 |
| Related | ADR-003 (RDS in Mumbai), ADR-004, ADR-005, ADR-020; NFR-01, NFR-04, NFR-11 |

## 1. What problem were we solving?
ADR-003 chose Amazon RDS for PostgreSQL in Mumbai. The question raised on 4 Dec 2026: for a new product, RDS adds infrastructure to run and cost; would Supabase or Aiven be enough now, with RDS introduced when usage grows?

## 2. What cannot be traded away (from ADR-003 and the architect documents)
- All patient data, logs and backups in Indian regions (NFR-11, DPDP). Real hospital data starts at go-live (about 12 Jan 2027), not "when usage grows": claims carry patient names, ages and diagnoses.
- Restore to any point in the last 7 days with at most 15 minutes lost; recovery within 4 hours (NFR-04). 99.9% a month (NFR-01).
- Encryption at rest with keys in an Indian KMS; audit log kept for a year; 180-day logs in India (CERT-In).
- Plain PostgreSQL with no vendor-only features, so the choice stays reversible (ADR-003).

## 3. Options

| | A. RDS PostgreSQL, Mumbai (ADR-003) | B. Supabase, Mumbai | C. Aiven for PostgreSQL |
|---|---|---|---|
| Data in India | Yes (ap-south-1, copy to ap-south-2) | Mumbai region exists; backup location, support access and sub-processors need written confirmation | Needs confirmation that a Mumbai region exists on AWS (not verified) |
| PITR 7 days, RPO 15 min | Built in | PITR is a paid add-on or plan feature; confirm for Mumbai and the plan | Plan-dependent windows (2, 14 or 30 days on the pricing page); a 7-day need means a higher plan |
| Private connection from our servers | Same VPC, security groups, no public endpoint | Public endpoint with allow-list, or PrivateLink (beta in early 2026, Team and Enterprise plans) | VPC peering available; adds peering and transfer cost |
| Keys in our own KMS | Yes, customer-managed KMS | Not confirmed | Not confirmed |
| Pipeline Migrate stage (ADR-020) | CodeBuild in the VPC reaches it directly | Needs allow-listed fixed IPs (often a NAT gateway, which has its own monthly cost) | Peering or allow-list |
| Audit trail of access | CloudTrail, IAM, Secrets Manager rotation | Vendor dashboard and logs | Vendor dashboard and logs |
| What we pay for | Instance, storage, backups; no scale-to-zero | Plan fee plus compute and PITR add-ons; most bundled features (auth, storage, realtime) unused | Plan fee; pure Postgres |
| Extra things to run | Subnet group, parameter group, backup settings (Terraform, once) | Another vendor, contract, DPA and security review | Another vendor, contract, DPA and security review |
| Moving later | Source for any future move | Dump and restore or logical replication to RDS; easy while we use no Supabase-only feature | Same |

Rough prices (indicative; check before deciding): RDS PostgreSQL `db.t4g.medium` single-AZ in Mumbai is listed at about $0.084 per hour (about $61 a month, third-party listing); Multi-AZ doubles the instance cost (ADR-003). Aiven lists plans from $5 to $270 a month, with PITR windows rising with the plan. Supabase prices change often and PITR and the HIPAA add-on are extras; get a quote for the exact plan.

## 4. Recommendation
1. **Developer machines and CI: no hosted database.** Local Docker (`backend/compose.yaml`) and Testcontainers. This already removes most of the cost the question is about.
2. **Staging and production: RDS in Mumbai, as in ADR-003**, small to start: staging single-AZ small instance; production Multi-AZ `db.t4g.medium` or similar, sized by the k6 test at 60 users (NFR-02). A claims desk at this scale needs a small instance. Move up to larger instances, a read replica and RDS Proxy later (architecture guide).
3. **Reason in one line:** the saving from Supabase or Aiven is small once PITR, a fixed egress path (NAT) or PrivateLink and a vendor review are added, while RDS is already in the approved design, sits in the same VPC as the servers and the pipeline, and the compliance items in section 2 are met by configuration, not by contract questions.
4. **If the decision is still to defer RDS**, the minimum conditions are: written confirmation for the chosen plan of Mumbai hosting, backup location, 7-day PITR, encryption, access logging and a data processing agreement; no vendor-only features (no Supabase Auth, storage or auth-based row security; plain SQL and Flyway only); a private path or a fixed allow-list for the application and the Migrate stage; and a rehearsed move to RDS before the first real hospital data. This ADR would then be amended and ADR-003 marked amended.

## 5. Disadvantages of the recommendation
- A monthly bill from day one for staging and production, with no scale-to-zero.
- RDS setup is part of the first Terraform work, which waits for the AWS account (ADR-019); until then, staging and production do not exist.
- AWS dependency; limited by using standard PostgreSQL only.

## 6. What happens at 10x?
Larger instance, read replica, RDS Proxy; then Aurora PostgreSQL (same engine); then a separate database per hospital group (ADR-003, ADR-005).

## 7. Proposed RDS configuration (4 Dec 2026, from the product owner)

| Parameter | Dev | Production |
|---|---|---|
| Instance | db.t4g.small | db.t4g.medium |
| vCPU | 2 | 2 |
| RAM | 2 GiB | 4 GiB |
| Storage | 20 GiB | 50 GiB |
| Utilization (hours of the month) | 23.7% (about 173 h, stopped outside working hours) | 100% (about 730 h) |
| Availability zones | Single | Single initially |
| Backup retention | 1 day | 7 days |
| RDS Proxy | No | No initially |

Points to settle before production (not blockers for dev):
1. **Production single-AZ against the requirements.** ADR-003 and NFR-01 (99.9% a month, about 43 minutes) assume Multi-AZ. A single instance has no automatic failover: an instance or AZ failure means a restore from backup or snapshot (RTO 4 hours, NFR-04, is met only if the restore is rehearsed), and minor-version maintenance restarts the instance. **Decided 4 Dec 2026:** production starts single-AZ and moves to Multi-AZ after the first few hospitals are onboarded (the number to be named by the Product Lead, with the risk of the interim accepted in writing). The switch is a modification with a short interruption. The remaining suggestions in this section are accepted as written.
2. **Point-in-time recovery needs 7 days retention in production** (set in the table) and the daily snapshot copy to ap-south-2 from the migration guide (not in the table; keep it for the data-in-two-regions rule).
3. **Burstable instances.** t4g is a burstable family. At sustained high load CPU credits run out and, in the default unlimited mode, extra credits are billed; watch `CPUCreditBalance` and move to a fixed-performance class (for example m7g or r7g) if it stays low. The 100% utilisation figure is about hours, not CPU.
4. **Storage.** gp3 with storage autoscaling enabled up to a stated ceiling, encrypted with a customer-managed KMS key in Mumbai.
5. **Dev.** Stop the instance outside working hours (RDS stops for at most 7 days at a time, then restarts itself). Dev data is synthetic.
6. Sizes are starting points; the k6 test at 60 users (NFR-02) and the first weeks of production decide changes.
