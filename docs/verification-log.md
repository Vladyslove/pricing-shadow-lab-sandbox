# Verification Log

This log records commands and measured durations for the curated milestone
history. The public history was assembled from a sanitized project snapshot;
its commit dates are the dates of reconstruction, not original development
dates.

## Stage A — Pricing Core

### Tests-first commit

- Commit: pending hash, `Stage A1: define pricing-core behavior with tests`
- Command: `.\gradlew.bat --no-daemon :pricing-core:test`
- Expected red: **FAILED**, test compilation reports missing pricing-core
  production types while those sources were temporarily withheld.
- Measured duration: **28.957s**.
- `.\gradlew.bat --no-daemon :pricing-core:spotlessCheck :pricing-core:checkstyleTest`
  — **BUILD SUCCESSFUL**, **42.335s**.
- Formatter and test Checkstyle passed; SpotBugs/JaCoCo not run in this
  tests-only commit.

### Implementation commit

- Commit: pending
- Command: `.\gradlew.bat --no-daemon :pricing-core:test`
- Result and duration: pending.
