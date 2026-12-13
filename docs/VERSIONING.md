# Версии сборок и выпуск

## Правило версии

В [приватной релизной сборке](CI_CD.md#выпуск) параметр `version` выбирает
тег JCV вида `X.Y.Z`. При пустом значении выбирается максимальная числовая
версия. Backend и frontend собираются из одного коммита выбранного тега.
Числовые части не имеют ведущих нулей. Lightweight и annotated tags поддерживаются.
Для локальных сборок и branch Verify без выбранного тега действуют следующие правила:

| Git на HEAD | Maven / `/api/v1/health` | JAR | Интерфейс |
|---|---|---|---|
| `0.2.0` | `0.2.0` | `backend-0.2.0.jar` | `0.2.0` |
| `1.0.0` | `1.0.0` | `backend-1.0.0.jar` | `1.0.0` |
| Без релизного тега | `0.0.0-<полный SHA>-SNAPSHOT` | `backend-0.0.0-<полный SHA>-SNAPSHOT.jar` | `dev` |

Теги другой формы, включая исторический `v0.1.0`, не являются релизными для новой
схемы. Исторические тег и GitHub Release остаются без изменений. При нескольких подходящих тегах на HEAD сборка без явного выбора завершается
ошибкой неоднозначности. Указанный тег проверяется отдельно и должен указывать на
HEAD. Другие теги на этом SHA не влияют на релизную версию. Неверный CI SHA
отклоняется.

[qoomon Maven Git Versioning Extension](https://github.com/qoomon/maven-git-versioning-extension/tree/v9.12.3)
меняет версии Maven reactor, parent и зависимости между модулями в памяти.
В релизной сборке параметр `-Dgit.tag="refs/tags/$RELEASE_VERSION"` задаёт расширению ровно
выбранный тег. Без параметра действует конфигурация Maven ниже.
В `.mvn/maven-git-versioning-extension.xml` включён `considerTagsOnBranches`:
проверяются теги текущего коммита, даже если checkout остаётся на ветке.
`git describe` и предыдущий релиз не используются. Константа `0.0.0-SNAPSHOT`
в POM — техническая исходная версия, которую **не нужно менять для выпуска**.

`scripts/git-version.sh` проверяет неоднозначность и согласованность Maven с Git
в фазе `validate` корневого reactor. Запускайте сборку из корня проекта.
Vite вызывает тот же скрипт и встраивает результат в интерфейс
во время сборки. Fixture test проверяет совпадение строгих шаблонов Maven и скрипта.
Backend получает версию через Spring Boot `build-info` из своего JAR.
`frontend/package.json` и lock file содержат техническую версию приватного npm-пакета;
она не определяет версию приложения и не обновляется при релизах.

## Локально и CI

Нужны Git, POSIX shell, Java 21 и Node согласно `frontend/package.json`.
Используйте Git checkout с тегами, а не ZIP исходников:

```bash
git fetch origin 'refs/tags/*:refs/tags/*'
sh scripts/git-version.sh
./mvnw -B clean verify
./mvnw -q help:evaluate -Dexpression=project.version -DforceStdout
npm --prefix frontend ci
npm --prefix frontend run build
npm --prefix frontend test
python3 -m unittest discover -s scripts/tests -v
java -jar "$(sh scripts/backend-jar.sh)"
```

Это проверка собранного JAR; для разработки через `spring-boot:run` используйте
`clean install -DskipTests` и `./mvnw -pl backend spring-boot:run`, как в
[README](../README.ru.md#быстрый-запуск). После смены коммита или тегов повторите
`clean verify` (JAR) или `clean install` (запуск через Maven). Общий селектор
`scripts/backend-jar.sh` требует ровно один `backend-*.jar` и отклоняет отсутствующие,
несколько устаревших JAR или симлинки. `.jar.original` не выбирается.

Для локальной проверки явно выбранного тега передайте полный ref обоим
инструментам. Например, для тега, уже указывающего на HEAD:

```bash
export GITHUB_REF="refs/tags/$VERSION"
./mvnw -B -Dgit.tag="$GITHUB_REF" clean verify
npm --prefix frontend run build
unset GITHUB_REF
```

Если IDE не может импортировать multi-module проект с расширением, официальный
workaround qoomon — Maven importer VM option `-Dversioning.disable=true`.
Обычные сборки выполняйте с включённым расширением.

Сборки разных тегов на одном SHA получают свои версии. Повторные сборки
одного тега различаются запуском и номером попытки. Правила проверки и
хранения описаны в [контракте артефактов](RELEASE_ARTIFACTS.md).

Тесты тегов выполняются во временных репозиториях без публикации тегов.
PR и push не запускают релизную сборку или доставку.
