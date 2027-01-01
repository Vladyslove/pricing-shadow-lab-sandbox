# Local Application Metrics Exercise

## Scope

This disposable local stack runs PostgreSQL, the API, pricing engine,
Prometheus, and Grafana with Podman Compose. It scrapes only the two local
application containers. OTLP metrics and tracing export remain disabled; no
AWS, EKS, Grafana Cloud, or production credentials are used.

All published ports bind to `127.0.0.1`. PostgreSQL has no published host port
or persistent volume. Grafana permits anonymous viewer access only on its
loopback-bound port; do not expose this stack to another network.

## Start

Run from the repository root in PowerShell:

```powershell
podman compose -f observability/local-compose.yaml config
podman compose -f observability/local-compose.yaml build pricing-engine
podman compose -f observability/local-compose.yaml build pricing-shadow-lab
podman compose -f observability/local-compose.yaml up --detach
```

Build the images sequentially to limit local memory use. Both build from this
checkout. Flyway initializes the disposable PostgreSQL container. The local
database credentials in Compose are synthetic and must not be reused outside
this exercise.

## Check

Wait for application startup and Flyway initialization, then generate a small
amount of local traffic and verify both services:

```powershell
Invoke-RestMethod http://localhost:18080/actuator/health
Invoke-RestMethod http://localhost:18081/actuator/health
Invoke-RestMethod http://localhost:19090/api/v1/targets
```

The Prometheus targets `pricing-shadow-lab` and `pricing-engine` should become
healthy after the first scrape interval. Open `http://localhost:13000` and
select **Local > Pricing Lab - Local Application Metrics**. The dashboard
shows target health, HTTP request rate, and JVM heap usage. It is local
short-retention data, not a production SLO or hosted Grafana dashboard.

## Stop

```powershell
podman compose -f observability/local-compose.yaml down
```

The stack is intentionally disposable and defines no persistent volumes.
