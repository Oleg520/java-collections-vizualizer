# CI/CD Java Collections Visualizer

JCV — приватный репозиторий. Продуктовые проверки и сборка выполняются в общей
Hyper-V VM DevPort (Ubuntu Server x64), deployment остаётся в отдельном
[infra](https://github.com/Oleg520/infra). Изменение CD отслеживается в
[infra #45](https://github.com/Oleg520/infra/issues/45); CI не меняет VDS.

| Workflow | Файл / job | Запуск | Лимит |
| --- | --- | --- | --- |
| Verify | verify.yml / verify | PR в main и manual branch | 35 мин |
| Verify image | production-image.yml / image | manual branch | 35 мин |
| Build release | build-release.yml / release | owner manual tag `X.Y.Z` | 35 мин |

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
failover при offline runner. Build release доступен владельцу по точному тегу на self-hosted runner. Первый шаг
проверяет repository, event, actor, triggering actor и полный ref до checkout.
Не назначать `jcv-ci-release-blocked` ни одному runner.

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
2. После согласованного merge выбрать коммит из истории main, содержащий
   новый workflow и согласованный раздел версии. С отдельного разрешения
   создать неизменяемый plain `X.Y.Z` тег на выбранном SHA.
3. Запустить Build release с полным `refs/tags/X.Y.Z`. Адрес API
   `https://visualizer.devport.ru` задан в release job и не требует ввода.
   Из UI выбрать тег. Через REST передать полный ref, чтобы тег отличался
   от одноимённой ветки.

   ```bash
   gh api repos/Oleg520/java-collections-vizualizer/actions/workflows/build-release.yml/dispatches \
     --method POST -H 'X-GitHub-Api-Version: 2026-03-10' \
     -f ref="refs/tags/$VERSION"
   ```

4. Проверить successful run, SHA, точный title, имена `release-SHA-ATTEMPT`
   и `backend-image-SHA-ATTEMPT`, хеши и привязку обоих ZIP. Ручные Verify и
   Verify image доступны независимо. Build release сам выполняет нужные тесты.
   Тег можно собрать повторно после продвижения main. Несколько версий могут
   указывать на один SHA. Сохраняйте доступный предыдущий запуск новым
   dispatch, если это требуется для повторного выбора старого артефакта.
5. Delivery в infra требует отдельного разрешения. Использовать runbook
   infra для preflight, release и recovery. Реальные run IDs, receipts и
   приёмку фиксировать в GitHub Issue или PR. Для тега со старым workflow
   использовать сохранённую main-сборку с SHA-only именами.

Теги со старым workflow, включая `0.3.10`, сохраняют прежний контракт
запуска с обязательным `api_origin`; не перемещать их для обновления workflow.

Workflow сверяет локальный checkout, точный remote tag (включая annotated)
и принадлежность истории main. Перед публикацией он снова проверяет тег и
ancestry. Перемещение или удаление выбранного тега останавливает сборку.
Контракты [versioning](VERSIONING.md),
[artifacts](RELEASE_ARTIFACTS.md) и [image](../docker/README.md) описывают содержимое сборки.

### Первая квалификация теговой сборки

После merge и отдельного разрешения владельца запустить согласованную
версию, когда завершена её продуктовая приёмка. Через REST сверить
`display_title`, exact SHA, run/attempt и привязку обоих архивов. Записать
длительность job и стадий, результаты регрессий и smoke. Локальным валидатором
infra проверить размеры и дайджесты, build-info JAR, frontend marker и origin,
OCI labels, связь точного JAR и обоих манифестов. Квалификация заканчивается на
проверке артефактов. Согласование этого workflow отдельно от продуктовой
приёмки 0.4.0. [Контракт infra](https://github.com/Oleg520/infra/blob/ec51401b627c364a4d970b7f0c8952f9514b121f/docs/tag-ref-qualification.md#qualified-contract)
