# Phase 30 — Argo CD Dev and Stage Applications

## Goal and topology

Install self-managed Argo CD `v3.6.7` into the existing short-lived EKS
cluster. Access its UI through local `kubectl port-forward`; no public load
balancer is created. Argo CD reconciles a cluster-level gp3 StorageClass and
separate dev/stage Applications from the public `main` branch.

Both environments use the published immutable ECR image
`sha-67b4542d8533005e5b9483f2dded2d81b3fc3b17`. No application source changes
occurred after the image's source commit. PostgreSQL runs in each namespace
with a 5 GiB EBS-backed PVC. Dev auto-syncs; stage requires manual promotion.

The AWS Free Plan eligible `c7i-flex.large` worker provides 2 vCPUs and 4 GiB.
The fixed EKS baseline is about $4.79/day; two 5 GiB gp3 claims add about
$0.84/month. Traffic and optional telemetry are excluded; these are estimates,
not hard spending caps.

## Secret bootstrap

Database passwords are generated locally and applied as Kubernetes Secrets in
`pricing-dev` and `pricing-stage`. Secret values are not stored in Git. EKS
encrypts Kubernetes Secrets with the cluster's customer-managed KMS key.
ExternalSecret templates are not included in the overlays until External
Secrets Operator and scoped AWS Pod Identity are configured. Manual Secret
rotation is a lab limitation.

## Tests-only commit

- Commit `c75bc43fef411a6a028b1879007c187d62a292f6`:
  `test: define dev and stage Argo deployment contract`.
- `.\gradlew.bat :test --tests
  com.lab.pricing.architecture.GitOpsPromotionManifestTest --console=plain`:
  **expected red**, exit 1; 5 tests completed, 3 failed, 14.60 s. The manifests
  still used placeholder image/database values and lacked PVC, StorageClass,
  and cluster Application resources.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 25 s. The first hook attempt reported a Spotless layout difference;
  `.\gradlew.bat spotlessApply --console=plain` fixed it in 3 s.

## Implementation commit

- Commit: pending; `feat: deploy dev and stage through Argo CD`.
- Fixes the ECR repository/tag and in-cluster PostgreSQL URL; adds a cluster
  StorageClass Application, 5 GiB PostgreSQL PVCs, and one app replica per
  environment. ExternalSecret templates are retained but not applied before
  ESO exists.
- The Argo CD installation manifest is pinned to `v3.6.7`.
- `.\gradlew.bat :test --tests
  com.lab.pricing.architecture.GitOpsPromotionManifestTest --rerun-tasks --console=plain`:
  passed, 22.79 s.
- `kubectl kustomize k8s/overlays/dev`, `kubectl kustomize
  k8s/overlays/stage`, and `kubectl kustomize k8s/cluster`: passed, 1.37 s total.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 41.47 s.
- `git diff --check`: passed, 0.21 s. Changed files are English-only and code
  lines are at most 100 characters.
- GitHub CI, Argo installation, and dev/stage sync: pending.
- SpotBugs and coverage verification are not applicable to this
  manifest/documentation phase.

## References

- [Argo CD v3.6.7 installation manifest][argocd-install]
- [Amazon EBS CSI driver](https://docs.aws.amazon.com/eks/latest/userguide/ebs-csi.html)

[argocd-install]: https://raw.githubusercontent.com/argoproj/argo-cd/v3.6.7/manifests/install.yaml
