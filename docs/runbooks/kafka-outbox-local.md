# Local Kafka Outbox Exercise

## Scope

The price-update outbox integration test starts an ephemeral Apache Kafka
broker and PostgreSQL database through Testcontainers. It verifies database
outbox publication, the stable Kafka record key, and the existing Avro payload.
Containers are discarded after the test.

This is not a persistent/shared Kafka broker and does not change the application's
default Kafka feature flags. It does not create AWS resources, EKS workloads,
topics in a shared cluster, or production credentials.

## Run the focused exercise

Requirements: Java 21, Gradle wrapper, and a working Docker-compatible runtime
such as Docker Desktop or Podman machine.

```powershell
$env:DOCKER_HOST = 'npipe:////./pipe/docker_engine'
.\gradlew.bat --no-daemon :test `
  --tests com.lab.pricing.events.PriceUpdateOutboxIntegrationTest `
  --rerun-tasks --console=plain
Remove-Item Env:\DOCKER_HOST -ErrorAction SilentlyContinue
```

The test starts Kafka and PostgreSQL containers itself. No manual topic
provisioning or AWS login is required. If the test is reported as skipped,
check that the local container runtime is available; a skipped test is not a
successful broker integration result.

For the inbound `price-updates` consumer, `PriceUpdateIntegrationTest` continues
to use Embedded Kafka as a faster focused test. Neither test represents a
deployed Kafka service.
