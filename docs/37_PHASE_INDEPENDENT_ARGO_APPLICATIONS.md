# Phase 37 — Independent Argo CD Applications

## Application boundaries

The Git repository remains a monorepo. Each environment now has one Argo CD
Application for the persistence/API service and another for the stateless
pricing engine:

| Environment | API Application | Engine Application | Sync behavior |
| --- | --- | --- | --- |
| Local | `pricing-shadow-lab-local` | `pricing-engine-local` | Automatic |
| Dev | `pricing-shadow-lab-dev` | `pricing-engine-dev` | Automatic |
| Stage | `pricing-shadow-lab-stage` | `pricing-engine-stage` | Manual |

The API overlays own the API Deployment/Service, PostgreSQL resources, and
environment namespace. Engine overlays contain only the engine Deployment and
internal Service. Aggregate environment overlays remain available for rendering
both services together; Argo CD points to the nested `api` or `engine` path.
Image references are pinned separately, enabling independent sync and rollback.

The deployment units share the `pricing-contracts` module and REST boundary.
Keep the request/response contract compatible when promoting or rolling back
only one service.

## Paths

- Local API: `k8s/overlays/local/api`
- Local engine: `k8s/overlays/local/engine`
- Dev API: `k8s/overlays/dev/api`
- Dev engine: `k8s/overlays/dev/engine`
- Stage API: `k8s/overlays/stage/api`
- Stage engine: `k8s/overlays/stage/engine`

The corresponding Argo CD Application manifests are in `k8s/argocd`. The
development and stage Application resources are not included in the cluster
infrastructure overlay; apply their manifests when bootstrapping or changing
the live Argo CD Application specifications.

## Sync and rollback

Change only the image tag in the service-specific overlay, then sync that
service's Application. Dev and local auto-sync; stage remains manual. Roll back
one service by reverting only its image tag and syncing only its Application.
Keep the REST contract backward-compatible across independently promoted images.

The currently deployed API Applications still own both services through the
old aggregate paths. During the first live handoff, temporarily disable pruning
on each API Application while changing it to the API-only path. Sync the API
Application, create and sync the matching engine Application so it adopts the
existing engine resources, then restore API pruning. Do not delete and recreate
the existing API Applications; keep their identities and stage's manual-sync
policy.
