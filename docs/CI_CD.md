# CI/CD Java Collections Visualizer

JCV — приватный репозиторий. Продуктовые проверки и сборка выполняются в общей
Hyper-V VM DevPort (Ubuntu Server x64), deployment остаётся в отдельном
[infra](https://github.com/Oleg520/infra). Изменение CD отслеживается в
[infra #45](https://github.com/Oleg520/infra/issues/45); CI не меняет VDS.

| Workflow | Файл / job | Запуск | Лимит |
| --- | --- | --- | --- |
| Verify | verify.yml / verify | PR в main и manual branch | 35 мин |
| Verify image | production-image.yml / image | manual branch | 35 мин |
| Build release | build-release.yml / release | owner manual exact main | 35 мин |

Verify исключает только README.md и docs/**/*.md. Для остальных PR сверить
effective merge SHA, actual checkout, результат Verify; если main изменился,
повторить проверку. Для docs-only сверить diff, ссылки и отсутствие code changes.
Не обходить required checks. Verify image требуется для изменений Docker,
runtime, image packager, JDK/base image и при квалификации инфраструктуры;
обычный PR не запускает его. В release реальный smoke обязателен.

## Runner

`devport-jcv`, repository-level, labels `self-hosted, linux, x64, devport-local`,
каталог `/home/runner/jcv`, systemd unit
`actions.runner.Oleg520-java-collections-vizualizer.devport-jcv.service`
под пользователем runner. Один экземпляр — одна job. VM и Docker общие с
Lesson Tracker/infra. Java 21, Node 22, Python 3.12+, Docker Engine с AppArmor,
Buildx и platform-specific image save. На self-hosted используется системный
Ubuntu OpenJDK 21 (`openjdk-21-jdk-headless`), доступный через `/usr/bin/javac`;
GitHub-hosted использует Temurin из `actions/setup-java`. Общая проверка
валидирует java/javac major 21 и явно задаёт `JAVA_HOME`/`PATH` до Maven.
Проверки маршрутизируются на runner
только для owner actor и triggering_actor, same-repo PR в main или ручной
branch, main и feat/, fix/, refactor/, chore/, docs/, ci/, test/.
Остальные Verify/Verify image используют hosted Ubuntu 24.04; это не автоматический
failover при offline runner. Release только trusted main; не назначать
`jcv-ci-release-blocked` ни одному runner.

Постоянный runner не является изолированной VM на job. Общий Docker и доступ
к Docker group дают практически root в госте; labels и workflow guards не
изолируют пользователя с write-доступом. Только доверенные private repositories,
код и зависимости. Не размещать постоянные production credentials, host Docker
socket, личные данные или реальные БД в госте. Сетевые ACL Hyper-V сохранять.
При подозрении на компрометацию остановить runner и пересоздать доверенный guest.

```bash
sudo apt install -y openjdk-21-jdk-headless
sudo -u runner java -version
sudo -u runner javac -version
sudo systemctl status actions.runner.Oleg520-java-collections-vizualizer.devport-jcv.service
sudo journalctl -u actions.runner.Oleg520-java-collections-vizualizer.devport-jcv.service -n 100 --no-pager
df -h
docker system df
```

Проверить [GitHub Runners](https://github.com/Oleg520/java-collections-vizualizer/settings/actions/runners)
перед запуском; не выключать VM/службу во время job. Checkout очищает workspace,
Maven выполняет clean verify, npm ci переустанавливает зависимости. Tool cache,
Maven/npm и Docker base/cache могут сохраняться. Java Formatter и IDE не нужны;
Verify проверяет Prettier для изменённых frontend-файлов (см. [README](../README.md#форматирование-исходников)).
Не увеличивать timeout без замеров и разрешения. Smoke использует
уникальные disposable container/network с job ownership label. Cleanup удаляет
только их, точный SHA-тег JCV и локальные bundles. После аварийной остановки
проверить остатки по run ID/attempt; не делать глобальный prune.

## Выпуск

1. Согласовать scope, выполнить ручную приёмку по [TESTING](TESTING.md).
   Запись значимого изменения в CHANGELOG Unreleased — до финального review.
   Подготовить согласованный раздел версии до merge последнего PR; не объявлять
   сборку или deployment успешным заранее.
2. После owner-approved merge запустить Verify вручную на main, проверить
   owner, exact SHA и success. Проверить, что SHA остаётся текущим main.
3. Создать один уникальный plain X.Y.Z tag на этом SHA. Не перемещать тег;
   не пересобирать прежнюю успешную версию. Запустить Build release на main,
   передав публичный HTTPS api_origin (например, https://visualizer.devport.ru).
4. Проверить successful run, SHA, tag, artifact names/digests. Сохраняются
   `release-SHA` и `backend-image-SHA` с прежними schema и 90d retention.
   Никакого deployment или GitHub Release автоматически.
5. Delivery в infra — отдельное разрешение; использовать текущий runbook infra,
   preflight, release и recovery. Зафиксировать реальные run IDs, receipts и
   приёмку в GitHub Issue/PR. Не подменять release artifact локальной пересборкой.

Build gate отвергает missing/failed/pending latest manual Verify, чужой actor,
неверный ref/SHA, неоднозначный тег и предыдущий successful Build release.
При каждом вызове gate проверяет локальную версию и актуальный remote tag
inventory через GitHub API, включая annotated tags. Удалённый, перемещённый
или дополнительный релизный тег блокирует выпуск; перед upload gate повторяется.
Контракты [versioning](VERSIONING.md),
[artifacts](RELEASE_ARTIFACTS.md) и [image](../docker/README.md) неизменны.
