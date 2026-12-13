# CI/CD Java Collections Visualizer

Публичная сборка бинарных артефактов отключена (`JCV_PUBLIC_BINARY_BUILD=disabled`).
Verify и Verify image остаются активными. Сборка для доставки выполняется
в приватном Infra по [согласованной схеме](https://github.com/Oleg520/infra/issues/106).
[План по историческим дистрибутивам](HISTORICAL_DISTRIBUTIONS.md) требует отдельного разрешения.

Публичный JCV выполняет продуктовые проверки и сборку на GitHub-hosted
`ubuntu-24.04`. Операции доставки с credentials выполняются оператором
в отдельном приватном репозитории. Формат передачи описан в
[контракте релизных артефактов](RELEASE_ARTIFACTS.md).

| Workflow | Файл / job | Запуск | Лимит |
| --- | --- | --- | --- |
| Verify | verify.yml / verify | PR в main, включая docs-only, или manual branch | 35 мин |
| Verify image | production-image.yml / image | manual branch | 35 мин |
| Build release | build-release.yml / release | отключён до checkout | 35 мин |

Для любого PR в main сверяйте effective merge SHA, actual checkout и результат
Verify. PR с изменениями только документации проходит тот же check `verify`.
Проверка Prettier применяется к изменённым файлам frontend. При изменении main
проверьте результат на новом effective merge SHA.

Verify image запускается отдельно при изменениях Docker, runtime, image
packager, JDK/base image и при квалификации runner. Dispatch указывает на
ветку кандидата. Сверяйте checkout SHA с кандидатом и фиксируйте версию Docker,
Buildx, свободное место и результат AppArmor smoke. Workflow использует
платформенный export Linux/amd64 и временные контейнер и сеть.

```bash
gh workflow run production-image.yml --ref "$BRANCH"
```

## Среда публичных проверок и прежней сборки

Все три workflow используют закреплённые SHA действий, `contents: read` и
checkout с `persist-credentials: false`. Для Maven устанавливается Temurin 21
через `actions/setup-java`, затем проверяются major версий java/javac и значения
`JAVA_HOME` и `PATH` для следующих шагов. Frontend использует Node 22 через
`actions/setup-node`. Python 3.12+ и Linux Docker предоставляет hosted image.
Build release ставит toolchain для скриптов из checkout выбранного тега.

Build release допускает только dispatch владельца из main в основном
репозитории. Первый шаг дополнительно проверяет точные значения repository,
event, actor, triggering actor и ref перед checkout. Для доступа к metadata
тега используется токен текущего job с правом чтения содержимого.

## Выпуск

1. Согласовать scope, выполнить ручную приёмку по [TESTING](TESTING.md).
   Запись значимого изменения в CHANGELOG Unreleased — до финального review.
   Если PR завершает согласованный scope релиза, согласовать номер версии с владельцем
   до финального review и перенести все входящие записи из Unreleased в раздел версии
   в этом же PR. Оставить Unreleased для последующих изменений. Отдельный PR только
   для оформления CHANGELOG — исключение. Не объявлять сборку или deployment успешным
   заранее.
2. После согласованного merge выбрать коммит из истории main, содержащий
   поддерживаемый контракт сборки и согласованный раздел версии. С отдельного разрешения
   создать неизменяемый plain `X.Y.Z` тег на выбранном SHA.
3. После отдельного разрешения использовать **Build private JCV release** в Infra
   для согласованного тега. Проверить SHA, запуск, попытку, хеши и доступность
   обоих архивов по процедуре Infra. Публичные Releases и Actions Storage
   исключены из этого процесса. Сохранить `/licenses.txt` вместе с SPA.
4. Доставка и восстановление находятся в ведении оператора и требуют отдельного разрешения.

Контракты [versioning](VERSIONING.md), [artifacts](RELEASE_ARTIFACTS.md)
и [image](../docker/README.md) описывают содержимое сборки.

### Историческая квалификация публичной сборки (отключена)

До merge сверить успешные hosted Verify и Verify image на точном кандидате.
Закрепление Verify как required check согласуется отдельно. Для docs-only PR
сверить тот же check после появления workflow на main.

Квалификация Build release выполняется с отдельного разрешения после
согласованного merge. Владелец запускает сборку из main на существующем теге
0.5.0. Сверить workflow identity, `display_title`, dispatch SHA, source SHA,
run/attempt, retention и два ZIP. Локальным валидатором потребителя проверить
размеры и дайджесты, build-info JAR, frontend marker и origin, OCI metadata
и связь того же JAR с обоими манифестами. Приёмка hosted CI заканчивается
проверкой артефактов. Доставка и recovery имеют отдельную авторизацию.
