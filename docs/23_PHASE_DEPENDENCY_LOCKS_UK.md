# Фаза 23 — Gradle dependency locks для Dependabot

## Коміт лише з тестом

- Коміт: `fe640bb test: guard Gradle dependency lock security`.
- Команда: `.\gradlew test --tests com.lab.pricing.architecture.GradleDependencyLockSecurityTest --console=plain`
- Очікуваний червоний результат: **FAILED**, lockfile містив відомі вразливі версії.
- Виміряний час: **25.5 s**.
- Pre-commit hook:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest` —
  **BUILD SUCCESSFUL, 1m 22s**.
- JaCoCo report запускався як фіналізатор тесту. SpotBugs і coverage verification
  у цьому tests-only коміті не запускалися.

## Коміт реалізації

- Коміт: цей коміт, `fix: lock patched Gradle dependency versions`.
- Додано кореневий `gradle.lockfile` з безпечними версіями для зафіксованих alerts.
- `.\gradlew dependencies --console=plain` — **BUILD SUCCESSFUL, 65.4 s**.
  Перевірено, що lockfile самостійно зберігає безпечні версії без глобального
  `resolutionStrategy.force`.
- `.\gradlew :test --tests com.lab.pricing.architecture.GradleDependencyLockSecurityTest --rerun-tasks --console=plain`
  — **BUILD SUCCESSFUL, 47.3 s**.
- `.\gradlew check --console=plain` — **FAILED, 185.6 s**: 37 тестів завершилися,
  2 впали через відсутні шляхи в наявному
  `KubernetesDeploymentManifestTest`; 11 тестів пропущені. Тести очікують
  `k8s/base/pricing-shadow-lab-deployment.yaml` і `k8s/base/config-map.yaml`,
  але tracked-файли лежать у `k8s/base/application/`. Це не змінені цим патчем
  файли.
- Під час `check` пройшли Spotless, Checkstyle та SpotBugs; JaCoCo report
  згенеровано. Кореневий JaCoCo coverage-verification gate не налаштований,
  тож coverage verification не запускалася.
- GitHub CI та новий Dependabot run: очікують push/merge; main поки не змінений.
