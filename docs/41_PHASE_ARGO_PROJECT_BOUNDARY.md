# Phase 41 — Argo CD AppProject Boundary

## Project policy

The dev/stage API and engine Applications use `pricing-lab-services`, an Argo
CD AppProject managed by the existing cluster-root Application. It permits only
this GitHub repository, the current cluster, and the `pricing-dev` and
`pricing-stage` namespaces.

The project allows the namespaced resource kinds currently rendered by the
service overlays: ConfigMaps, Deployments, PersistentVolumeClaims, and Services.
The only allowed cluster-scoped kind is Namespace, required because the API
overlays declare their destination namespaces. The cluster-root Application
remains in Argo CD's `default` project because it manages cluster infrastructure.
The local example Application also remains in `default`.

`Namespace` is cluster-scoped, so this AppProject cannot restrict its name.
Allowing this kind means a trusted service overlay could declare another
Namespace. A stricter future boundary would move namespace ownership to the
cluster project and remove Namespace resources from the service overlays; that
requires a separate, guarded ownership handoff.

## Applying the project

The cluster-root Application auto-syncs the AppProject from
`k8s/cluster/pricing-lab-services-project.yaml`. After it is healthy, apply the
four service Application manifests in `k8s/argocd` to update their project
references. Dev remains auto-sync; stage remains manual-sync after dev health
is verified.

This adds no workload, image build, or AWS resource. An AppProject is an Argo CD
policy object, not a separate GitHub repository.

## Verification

### Tests-only commit

Commit `eaf36a02e96c133ae98507351085b0c5d4ca2069`
(`test: constrain pricing Argo Applications`):

- Expected red: 3 of 9 tests failed before the project policy was added;
  38.30 seconds.

  ```powershell
  .\gradlew.bat :test --tests `
    com.lab.pricing.architecture.GitOpsPromotionManifestTest --console=plain
  ```

- `.\gradlew.bat spotlessCheck checkstyleTest --console=plain` — passed;
  36.36 seconds.
- SpotBugs and JaCoCo coverage verification were not run. The JaCoCo report ran
  as the test task's finalizer.

### Implementation commit

`feat: restrict service Applications with an AppProject`:

- Focused test, Spotless, Checkstyle, and SpotBugs command passed in 59.02
  seconds:

  ```powershell
  .\gradlew.bat spotlessCheck checkstyleMain checkstyleTest spotbugsMain `
    spotbugsTest :test --tests `
    com.lab.pricing.architecture.GitOpsPromotionManifestTest --console=plain
  ```

- All module checks, including configured JaCoCo coverage verification, passed
  in 6.12 seconds:

  ```powershell
  .\gradlew.bat :pricing-contracts:check :pricing-core:check `
    :pricing-engine-service:check :workflow-core:check --console=plain
  ```

- Kustomize rendering and Kubernetes server-side dry-runs passed in 42.04
  seconds. No resources were applied.
- CI results are pending the pull request.
