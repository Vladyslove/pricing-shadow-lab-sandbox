# Фаза 24 — ECR permission для публікації image

## Коміт лише з тестом

- Коміт: `ad5fb0e test: require ECR manifest read permission`.
- Команда: `terraform -chdir=terraform/aws-foundation test -no-color`.
- Очікуваний червоний результат: **FAILED**, 2 passed, 1 failed:
  policy не містила `ecr:BatchGetImage`.
- Виміряний час: **10.8 s**.
- Terraform test використовує mock provider; repository ARN задано override-ом
  під час планування, без звернення до AWS.
- Pre-commit hook:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest` —
  **BUILD SUCCESSFUL, 41 s**. SpotBugs і JaCoCo не стосуються цього Terraform
  тестового коміту.

## Коміт реалізації

- Коміт: цей коміт, `fix: allow ECR manifest checks during image push`.
- Додано `ecr:BatchGetImage` до вже обмеженої ECR repository policy.
- `terraform -chdir=terraform/aws-foundation fmt -check` —
  **успіх, 0.2 s**.
- `terraform -chdir=terraform/aws-foundation validate -no-color` —
  **успіх, 11.5 s**.
- `terraform -chdir=terraform/aws-foundation test -no-color` —
  **успіх, 3/3 тести, 11.5 s**.
- `terraform -chdir=terraform/aws-foundation init -backend=false -input=false -lockfile=readonly`
  — **FAILED, 0.7 s**: локальна AWS session мала недійсний token під час
  STS credentials validation. Terraform Apply не запускався, AWS ресурси
  цим викликом не змінювалися.
- GitHub PR validation ще не запускалася. AWS Apply не запускався; потрібен
  перегляд і ручне схвалення плану.
- Publish retry успішно зібрав image та завантажив layer blobs, але manifest
  отримав ECR `403`; image не опубліковано.
