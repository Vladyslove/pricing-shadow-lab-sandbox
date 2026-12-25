# Phase 27 — EKS: IAM та контроль вартості

## Кошторис для тижневого запуску

Перевірка виконана 2026-12-25 для `eu-north-1`, 168 годин, одного кластера,
одного `t3.medium`, 20 GiB gp3, одного публічного IPv4 та одного KMS key.

| Компонент | Розрахунок на 168 годин | Оцінка |
| --- | --- | ---: |
| EKS 1.37, Standard Support | 168 × $0.10 | $16.80 |
| EC2 `t3.medium` Linux | 168 × $0.0432 | $7.26 |
| Публічний IPv4 вузла | 168 × $0.005 | $0.84 |
| gp3 root volume, 20 GiB | 20 × $0.0836 × 168/730 | $0.38 |
| KMS customer-managed key | $1/місяць × 168/730 | $0.23 |
| **Базова оцінка** |  | **$25.51** |

Це оцінка фіксованих компонентів, не жорстка межа витрат. Вона не включає
міжзонний трафік, вихідний трафік в інтернет, майбутні PostgreSQL PVC,
логи та податки. Немає NAT Gateway, Load Balancer чи EKS Capabilities.
CloudWatch control-plane logs не ввімкнені. AWS Budgets надсилає сповіщення,
але не зупиняє витрати автоматично.

Поточний Terraform default `1.34` перейшов на Extended Support 2026-12-02.
За нього лише EKS control plane коштує $0.60/год, або $100.80 за тиждень;
базова сума з рештою компонентів була б близько $109.51. Для кошторису до
$30/тиждень default змінено на `1.37`, що станом на перевірку перебуває у
Standard Support до 2027-12-01.

## Інцидент і виправлення

Apply run `51786344742` створив VPC, Internet Gateway, EKS IAM roles та KMS
key, але зупинився на `ec2:CreateSubnet` і `ec2:CreateRouteTable`. Підмережі,
кластер і node group не створені. Причина — умова `aws:RequestTag` застосовувалась
до авторизації на наявному VPC ARN, де потрібна перевірка його resource tags.

Policy розділяє ці дозволи: створення subnet і route table дозволене тільки
в `pricing-lab-platform-vpc` з тегами `ManagedBy` та `Purpose`; нові дочірні
ресурси додатково обмежені регіоном, їхніми request tags та шаблоном Name.
Дозвіл `CreateTags` вимагає обидва ownership tags і зберігає allowlist ключів.

## Tests-only commit

- Commit `90165dd071cedf398e052ea164a27ea455c61bbd`:
  `test: scope EKS child network creation to tagged VPC`.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  **очікуваний red**, exit 1; 6 passed, 1 failed, 8.05 s. Нові перевірки
  впали через відсутні окремі дозволи для VPC та tagged child resources.
- `terraform fmt -check -recursive`: passed, 0.41 s.
- Pre-commit:
  `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 42 s.

## Implementation commit

- Commit: цей implementation commit;
  `fix: scope EKS network creation and select standard-support version`.
- Змінює IAM conditions, EKS default version та cloud cost documentation.
- `terraform fmt -check -recursive`: passed, 0.32 s.
- `terraform -chdir=terraform/bootstrap validate -no-color`: passed, 9.85 s.
- `terraform -chdir=terraform/bootstrap test -no-color`:
  passed, 7/7, 11.10 s.
- `terraform -chdir=terraform/aws-foundation validate -no-color`:
  passed, 14.10 s.
- `terraform -chdir=terraform/aws-foundation test -no-color`:
  passed, 3/3, 8.79 s.
- `git diff --check`: passed, 0.33 s. Усі змінені рядки не довші за 100
  символів.
- `sh ./gradlew --no-daemon spotlessCheck checkstyleMain checkstyleTest`:
  passed, 35.71 s.
- SpotBugs, JaCoCo report і coverage verification не запускались:
  зміни лише Terraform та документації.
- GitHub CI та новий Bootstrap plan/apply: pending. До merge fix та окремого
  reviewed plan нові AWS-ресурси не створювати.

## Джерела цін

- [Amazon EKS pricing](https://aws.amazon.com/eks/pricing/)
- [EKS Kubernetes version lifecycle][eks-lifecycle]
- [Amazon VPC public IPv4 pricing](https://aws.amazon.com/vpc/pricing/)
- [AWS KMS pricing](https://aws.amazon.com/kms/pricing/)

[eks-lifecycle]: https://docs.aws.amazon.com/eks/latest/userguide/kubernetes-versions.html
