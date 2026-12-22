# ADR 0015: Keep the Framework Baseline on Patched Dependencies

- Status: Accepted

## Context

Dependabot reported critical advisories in the Spring Boot-managed Tomcat,
Spring Framework, Netty, and HttpClient versions. Spring Boot 3.5.16 still
selected the affected versions. A 3.5 patch upgrade would not clear the
reported criticals.

## Decision

Align the Spring Boot Gradle plugin and dependency BOM at 4.2.1. Use compatible
DGS 12.2.0 and Springdoc 3.3.0 releases, and prefer the Boot 4 starters for
MVC, Jackson, Kafka, and Flyway. Keep framework transitive versions managed by
the BOM rather than applying independent version overrides.

## Consequences

- The resolved baseline uses Spring Framework 7.1.1, Tomcat 11.0.30, Netty
  4.2.22.Final, and BOM-managed HttpClient 5.6.5.
- Jackson 3 and Spring Batch 6 package/API changes require coordinated source
  updates and tests.
- Dependency submission must be refreshed after the upgrade; remaining alerts
  need individual review rather than blanket dismissal.
- A successful dependency submission refreshes the graph but does not by itself
  prove every Dependabot alert has closed.
- The critical alerts shown for this baseline were cleared; the remaining
  high/moderate alerts are separate triage items.
