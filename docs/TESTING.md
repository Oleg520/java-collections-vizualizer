# Проверки и измерения

Установите зависимости по [быстрому запуску](../README.md#быстрый-запуск).
Для tooling нужны Python 3.12+ и Git с тегами, для проверки образа — локальный
Linux Docker с AppArmor. Chromium и автоматические браузерные тесты не нужны.

```bash
./mvnw -B clean verify
npm --prefix frontend ci
npm --prefix frontend run format:check
npm --prefix frontend run build
npm --prefix frontend test
python3 -m unittest discover -s scripts/tests -v
```

Команды выполняются из корня. Verify проверяет изменённые frontend-файлы
без массового форматирования; локально учитываются tracked изменения.
Проверка образа выполняется отдельно, после сборки и проверки JAR:

```bash
python3 scripts/package-image.py --jar "$(sh scripts/backend-jar.sh)" \
  --revision "$(git rev-parse HEAD)" --verify-only
```

Локальный проверочный образ можно удалить по его точному SHA-тегу; CI
очищает свои временные контейнеры, сети, образ и выходные каталоги.
На тегированном checkout проверяется версия JAR, но `--verify-only`
не создаёт релизный артефакт. См. [контракт образа](../docker/README.md).

## Автоматические регрессии

| Область | Проверки |
| --- | --- |
| HashMap | `HashMapEngineTest`, `HashMapPhysicalIdentityTest`: операции против JDK, инварианты, treeify/resize/split, физическая идентичность, неизменяемость снимков |
| ArrayList | `ArrayListEngineTest`, `ArrayListApiTest`: 10 000 seeded операций против JDK, конструкторы/ёмкость, сдвиги, null/duplicates, occurrence IDs, growth buffers, compact round trips |
| API/сессии | `ApiIntegrationTest`, `ApiLimitsIntegrationTest`, `SessionLifecycleTest`, `SessionStoreTest`, protocol/serialization/admission fixtures: revision, изоляция, TTL, slot reuse, ограничения и отклонение без мутации |
| Frontend | `api.test.ts`, `sessionConnection.test.ts`: lost response, 409/429/5xx, Retry-After, generic 404, совместимость, очереди и восстановление без автоматического повтора |
| Trace и представление | `arraylist.test.ts`, `hashmap.test.ts`, graph/layout/identity/transitions, `collectionViews.test.ts`, `history.test.ts`, `DetailValue.test.tsx`: malformed refs, физические связи, результаты только на последнем кадре, 12 trace и границы навигации |
| Каталог | `ScenarioCatalogTest`, `ScenarioBaselineTest`: порядок, строгое чтение, 144 отпечатка исходных сценариев и следующих RESET/вставок |
| Dev split | `LocalScenarioApiTest`, `scenarioFocus.test.ts`: один POST и одна revision, семантический переход, история |
| JAR | `ScenarioJarIT` в Maven verify: запуск упакованного backend, наличие публичных YAML и отказ обоим локальным ID даже с dev-профилем |
| RU/EN | Java localization fixtures и Vitest в `src/i18n`: semantic events, ключи/параметры, fallback, сохранение языка, escaping |
| Релиз | Python fixtures: точные Git-версии, release gate, manifest, image identity и Docker smoke command; реальный образ проверяет security/runtime |

Покрыты 2400 псевдослучайных операций HashMap против Java 21, структурные
инварианты после каждой операции и все девять сценариев при capacity 0/16/32/64. Для `bucket-lifecycle` проверяются
зафиксированные состояния каждой операции, порядок resize и treeification,
форма дерева из трёх узлов и переход к списку из двух. API-тест проверяет
компактный trace и обычный RESET после сценария.
ArrayList проверяет все девять сценариев, включая предельные размеры.
Проверки алгоритма и API не заменены тестами frontend. Проверка полного
архива и HTTP-изоляции запускается после упаковки в `./mvnw -B clean verify`.
[Baseline и замеры](verification/scenarios/baseline.md).

## Ручная приёмка и границы покрытия (#76)

Удаление Playwright означает сознательный отказ от автоматической проверки
реального браузера и сквозной связки UI/API. Не считать нижние уровни
эквивалентом удалённым тестам. Перед релизом и после затрагивающих UI изменений
владелец проверяет на локальном стенде:

- HashMap/ArrayList: операции, все сценарии, смена коллекции и конструктора,
  split/treeify, рост буфера, null/empty, результат и исторические кадры.
- `bucket-lifecycle`: девятый сценарий HashMap в RU/EN, ёмкости 0 → 16 → 32 → 64,
  дерево с тремя узлами и переход к списку из двух при удалении K4.
- Локальные split 6/7 и 2/7: одна запись в истории, кнопка «К ключевому кадру», возможность выбрать физические копии L3/L1 и вернуться к ним из истории.
- Воспроизведение: rewind, replay без API-запросов, история и сворачивание,
  смена скорости и reduced motion; SVG-переходы и сохранение физической selection.
- Desktop, короткий desktop, 412 и 320 px: размеры панелей, scroll, touch,
  keyboard/focus, zoom/pan, длинные значения, отсутствие перекрытий.
- RU/EN: смена языка при активном playback и in-flight запросе, сохранение
  истории, selection, формы, настроек, ошибки/cooldown и document metadata.
- Backend restart, потерянный ответ, 409/429/503, generic 404 и strict lifecycle:
  отображение последнего состояния/ошибки, отсутствие зависшего spinner,
  единственное явное восстановление, отсутствие повторных мутаций.
  Нижние уровни проверяют transport/admission, но не реальное взаимодействие
  mounted React hooks, браузера и backend.

Исторические скриншоты и протоколы в [verification](verification/README.md)
сохранены как датированное свидетельство; их браузерные команды относятся к
предыдущему дереву Git, не к текущим инструкциям.

## CI для pull request

[CI/CD](CI_CD.md) описывает доверенный маршрут, ограничения и release gate.
Обычный Verify не выполняет Docker image smoke и не обращается к production.
Обязательные проверки должны быть green на итоговом effective merge SHA.
Verify image и Build release повторно проверяют JAR перед реальным container smoke.

## Backend observability

`./mvnw clean verify` includes lifecycle/streaming metric tests and a real HTTP
test of separate application/management listeners. Local access, metric
semantics and the local baseline/candidate comparison are documented in
[backend diagnostics](OBSERVABILITY.md). No public management route or production
load test is required.

## Совместимость сериализации

`dto/SerializationContractTest` сравнивает фиксированные запросы, ошибки, состояния
и full/compact trace обеих коллекций с `backend/src/test/resources/contracts/wire-current.json`.
Эталон получен на main после PR #38 (`350b653`) и проверен до и после переноса типов.
Сравнение JSON учитывает значения, null и порядок массивов; порядок полей объектов свободный.

## Измерение ресурсов

Измерение ресурсов на отдельном локальном тестовом backend создаёт 19 сессий,
проверяет все сценарии HashMap при 0/16/32/64 и исполняет большие split и два пакета
параллельных сценариев.

```bash
java -Xms64m -Xmx256m -jar "$(sh scripts/backend-jar.sh)"
# В другом терминале; Python 3, без дополнительных пакетов:
python3 scripts/profile.py --pid JAVA_PID --jcmd "$JAVA_HOME/bin/jcmd"
```

`--pid` и `--jcmd` необязательны; для RSS и retained heap нужны Linux / локальный
JDK. Проба вызывает GC только при явном указании jcmd. `--encoding full` позволяет
сравнить старый формат, если отдельный локальный backend запущен с
`ALLOW_FULL_TRACE=true`. В публичном процессе этот режим оставляйте выключенным.
Вывод: `docs/verification/resource-profile.json`.
Результаты и границы измерений: [ресурсные измерения](verification/README.md).


## RU/EN: обновление fixture

При намеренном изменении semantic event contract перегенерируйте и проверьте
fixture:

```bash
./mvnw -pl backend -am -Dtest=LocalizationEventContractTest -DupdateLocalizationFixtures=true -Dsurefire.failIfNoSpecifiedTests=false test
```

Fixture включает 49 типов событий и 139 семантических примеров. Сценарий
`bucket-lifecycle` добавляет правый переход при поиске и правое вращение
при удалении. Тесты требуют RU/EN coverage для всех зарегистрированных вариантов.
