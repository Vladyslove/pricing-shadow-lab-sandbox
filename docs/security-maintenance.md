# Dependency Security Review

This runbook describes the repository's manual Dependabot alert review cadence.
Automatic Dependabot security-update pull requests remain disabled.

## Weekly Review

1. Enable Dependabot alerts in **Settings > Code security and analysis**.
2. Review open alerts and verify each package, affected version, and patched
   version against the current dependency graph and `gradle.lockfile`.
3. Address confirmed findings through a reviewed dependency update. Dismiss an
   alert only with a documented, verified reason.
4. Record the review date, alert counts by severity, and actions in the log below.
5. Disable Dependabot alerts again after the review, per the current operating
   preference.

Alerts are unavailable while disabled. This weekly process can delay detection
of newly disclosed vulnerabilities by up to one review interval; it is not
continuous monitoring. Dependabot alerts and automatic security updates are
separate settings.

## Review Log

### 2026-12-25

- Status: alerts are disabled. The last observed set before disabling was
  7 open: 5 high and 2 moderate. Current count is unavailable while disabled.
- Action: review weekly; keep automatic update PRs disabled.
