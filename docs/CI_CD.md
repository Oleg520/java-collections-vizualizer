# CI/CD Java Collections Visualizer

Публичный JCV выполняет продуктовые проверки и сборку на GitHub-hosted
`ubuntu-24.04`. Операции доставки с credentials выполняются оператором
в отдельном приватном репозитории. Формат передачи описан в
[контракте релизных артефактов](RELEASE_ARTIFACTS.md).

| Workflow | Файл / job | Запуск | Лимит |
| --- | --- | --- | --- |
| Verify | verify.yml / verify | PR в main, включая docs-only, или manual branch | 35 мин |
| Verify image | production-image.yml / image | manual branch | 35 мин |
| Build release | build-release.yml / release | owner manual main, optional `version` | 35 мин |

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

## Среда сборки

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
   заранее. Следовать [общему стандарту DevPort](https://github.com/Oleg520/infra/blob/main/docs/ci-cd-standard.md#changelog-and-release-preparation).
2. После согласованного merge выбрать коммит из истории main, содержащий
   поддерживаемый контракт сборки и согласованный раздел версии. С отдельного разрешения
   создать неизменяемый plain `X.Y.Z` тег на выбранном SHA.
3. Запустить Build release из main. Поле `version` необязательное: пустое выбирает максимальный числовой X.Y.Z тег, непустое — точный тег. Адрес API
   `https://visualizer.devport.ru` задан в release job и не требует ввода.

   ```bash
   gh workflow run build-release.yml -R Oleg520/java-collections-vizualizer \
     --ref main -f version="$VERSION"
   ```

4. Проверить successful run, dispatch SHA и source SHA, точный title, имена `release-v2-VERSION-SHA-ATTEMPT`
   и `backend-image-v2-VERSION-SHA-ATTEMPT`, хеши, срок хранения и привязку обоих ZIP. Ручные Verify и
   Verify image доступны независимо. Build release сам выполняет нужные тесты.
   Тег можно собрать повторно после продвижения main. Несколько версий могут
   указывать на один SHA. Сохраняйте доступный предыдущий запуск новым
   dispatch, если это требуется для повторного выбора старого артефакта.
5. Delivery в infra требует отдельного разрешения. Использовать runbook
   infra для preflight, release и recovery. Реальные run IDs, receipts и
   приёмку фиксировать в GitHub Issue или PR. Infra отдельно подтверждает
   фиксацию runtime и автоматическую публикацию recovery для текущего и предыдущего
   релизов. Ручной recovery-checkpoint для штатного выпуска отменён.
   [Порядок приёмки recovery](https://github.com/Oleg520/infra/blob/main/docs/backup-recovery.md#accept-recovery-publication)
   Сохранённые артефакты старого формата остаются совместимыми.

Старые теги можно собрать через новый main workflow, если исходник имеет совместимый контракт сборки. Неподдерживаемые теги не перемещать; использовать сохранённые артефакты или согласовать отдельный выпуск.

Workflow сверяет локальный checkout, точный remote tag (включая annotated)
и принадлежность истории main. Перед публикацией он снова проверяет тег и
ancestry. Перемещение или удаление выбранного тега останавливает сборку.
Контракты [versioning](VERSIONING.md),
[artifacts](RELEASE_ARTIFACTS.md) и [image](../docker/README.md) описывают содержимое сборки.

### Квалификация hosted CI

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
