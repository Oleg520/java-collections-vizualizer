# Проверки и измерения

Установите зависимости по [быстрому запуску](../README.ru.md#быстрый-запуск).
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
| LinkedList | `ListContractTest`, `LinkedListEngineTest`, `LinkedListApiTest`, `linkedlist.test.ts`: общие операции против JDK, направление и шаги обхода, стабильность ID, инварианты по фазе, порядок записей, full/compact, health и восстановление сессии, координаты и точная подсветка ссылок |
| API/сессии | `ApiIntegrationTest`, `ApiLimitsIntegrationTest`, `SessionLifecycleTest`, `SessionStoreTest`, protocol/serialization/admission fixtures: revision, изоляция, TTL, slot reuse, ограничения и отклонение без мутации |
| Frontend | `api.test.ts`, `sessionConnection.test.ts`: lost response, 409/429/5xx, Retry-After, generic 404, совместимость, очереди и восстановление без автоматического повтора |
| Trace и представление | `arraylist.test.ts`, `hashmap.test.ts`, graph/layout/identity/transitions, `collectionViews.test.ts`, `useTracePlayback.test.ts`, `DetailValue.test.tsx`: malformed refs, физические связи, результаты только на последнем кадре, замена trace, перемотка и повтор полного сценария, сброс и защита от устаревших таймеров |
| Каталог и executor | `ScenarioCatalogTest`, `ScenarioExecutorTest`: строгая схема, диагностика, порядок, границы trace, аргументы, типизированный null, конструкторы и сохранение ID |
| Все публичные сценарии | `PublicScenarioApiTest`: определения из YAML, порядок и RU/EN в API, один POST и одна revision, декодирование compact-кадров, GET, конфликт и последующий RESET |
| JAR | `ScenarioJarIT` в Maven verify: состав архива сверяется с исходными ресурсами, процесс JAR обслуживает все коллекции и отклоняет удалённые и неизвестные ID |
| RU/EN | Java localization fixtures и Vitest в `src/i18n`: semantic events, ключи/параметры, fallback, сохранение языка, escaping |
| Релиз | Python fixtures: точные Git-версии, release gate, manifest, image identity и Docker smoke command; реальный образ проверяет security/runtime |

Seeded-тесты сравнивают операции с Java 21. Структурные регрессии проверяют
переходы HashMap, включая 6/7 и 2/7, физические ссылки на рабочих кадрах и размер
compact-ответа при большом split. Проверка `bucket-lifecycle` следит за смысловыми
переходами от списка к дереву, обратно к списку и к пустому бакету.

Изменения допустимых YAML автоматически подхватываются продуктовым API-тестом.
Тесты механизмов используют небольшие независимые команды и фикстуры.
[Миграционная проверка исходных сценариев](verification/scenarios/baseline.md).

## Ручная приёмка и границы покрытия (#76)

Удаление Playwright означает сознательный отказ от автоматической проверки
реального браузера и сквозной связки UI/API. Не считать нижние уровни
эквивалентом удалённым тестам. Перед релизом и после затрагивающих UI изменений
владелец проверяет на локальном стенде:

- HashMap/ArrayList: операции, все сценарии, смена коллекции и конструктора,
  split/treeify, рост буфера, null/empty, результат и ранние кадры воспроизведения.
- LinkedList: запустить Bidirectional Traversal и сравнить next/prev на границе
  половин. Проверить append, вставки в начало, середину и конец, а также
  вставку в пустой список. При шаге и воспроизведении карточки плавно
  освобождают слот, новый узел с полями null появляется без наложения.
  Проверить мгновенный показ кадра при перемотке и reduced motion, затем
  присваивания item, next, prev и пропуск null → null. Карточки
  остаются на местах во время инициализации и перепривязки. Стрелки между соседями прямые,
  обходные next и prev идут выше и ниже ряда. Проверить удаление с концов,
  по индексу и по значению, включая единственный узел и промах. При clear
  и удалении карточки остаются до COMMITTED. Проверить подписи first/last
  на одной высоте, переходы к null, выбор узла на шаге назад, reduced motion
  и смену коллекции при потерянном ответе HTTP reset.
- `bucket-lifecycle`: девятый сценарий HashMap в RU/EN, ёмкости 0 → 16 → 32 → 64,
  дерево с тремя узлами и переход к списку из двух при удалении K4.
- Воспроизведение: выполнить две команды подряд, запустив вторую с раннего кадра
  первой. Сервер применяет её к текущему состоянию, а плеер и инспектор показывают
  только новую trace. Проверить полный многооперационный YAML-сценарий, итог на
  последнем шаге, rewind и replay без API-запросов, сворачивание, скорость,
  reduced motion, SVG-переходы и сохранение физической selection.
- Desktop, короткий desktop, 412 и 320 px: размеры панелей, scroll, touch,
  keyboard/focus, zoom/pan, длинные значения, отсутствие перекрытий.
- RU/EN: смена языка при активном playback и in-flight запросе, сохранение
  trace, cursor, selection, формы, настроек, ошибки/cooldown и document metadata.
- Backend restart, потерянный ответ, 409/429/503, generic 404 и strict lifecycle:
  отображение последнего состояния/ошибки, отсутствие зависшего spinner,
  очистка плеера при восстановлении, единственное явное восстановление,
  отсутствие повторных мутаций. Старая trace не возвращается после смены
  коллекции или конструктора во время запроса.
  Нижние уровни проверяют transport/admission, но не реальное взаимодействие
  mounted React hooks, браузера и backend.

Исторические скриншоты и протоколы в [verification](verification/README.md)
сохранены как датированное свидетельство; их браузерные команды относятся к
предыдущему дереву Git, не к текущим инструкциям.

## CI для pull request

[CI/CD](CI_CD.md) описывает GitHub-hosted CI, область проверок и правила выпуска.
Verify запускается для всех PR в main, включая изменения только документации.
Сверяйте результат проверки с итоговым effective merge SHA.
Verify image и приватная релизная сборка проверяют контейнер с тем же JAR,
который прошёл тесты в соответствующем запуске.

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

Фикстура фиксирует варианты событий и структурированные параметры.
`LocalizationEventContractTest` получает их из независимых операций движков.
Vitest проверяет локализацию этих вариантов для RU и EN.
