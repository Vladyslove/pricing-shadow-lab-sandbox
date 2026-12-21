# Local Git Hooks

Configure this clone once to use the repository-managed hooks:

```shell
git config --local core.hooksPath .githooks
```

The pre-commit hook runs Spotless and Checkstyle and blocks the commit if either
check fails. It does not run tests; the full Gradle verification remains in CI.
The `core.hooksPath` setting is local Git configuration and is not committed.
