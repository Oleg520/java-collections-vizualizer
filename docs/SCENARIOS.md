# Каталог сценариев

Чтобы добавить сценарий из поддерживаемых операций, создайте один файл
`backend/src/main/resources/scenarios/hashmap/<id>.yaml` или
`backend/src/main/resources/scenarios/arraylist/<id>.yaml` и пересоберите backend.
Spring находит ресурсы при запуске. Каталог проверяет их до обслуживания запросов
и определяет порядок в интерфейсе. Изменения Java и React для нового сценария не нужны.

```yaml
collection: ARRAY_LIST
id: explicit-zero-example
order: 100
ru:
  title: "Нулевая ёмкость"
  description: "Первая запись увеличивает ёмкость до 1."
en:
  title: "Zero capacity"
  description: "The first insertion grows capacity to 1."
constructor: {mode: EXPLICIT, capacity: 0}
operations:
  - {type: ADD, element: {type: "NULL"}}
  - {type: ADD, element: {type: STRING, value: "null"}}
  - {type: ADD, element: {type: INTEGER, value: 42}}
```

- `id` совпадает с именем файла и уникален во всём каталоге. Допустимы
  строчные латинские буквы и цифры, разделённые дефисами. ID начинается с буквы.
- `order` уникален внутри коллекции, от 1 до 10 000. Можно оставлять промежутки.
  Два локальных split занимают позиции 9999 и 10 000. Для обоих языков
  обязательны `title` и `description`.
- `constructor` обязателен. `DEFAULT` без `capacity` выбирает обычный конструктор.
  `EXPLICIT` требует ёмкость 16, 32 или 64 для HashMap и целую ёмкость от 0 до 256 для ArrayList.
  Сценарий начинает с RESET на выбранном конструкторе. RESET в списке операций
  использует тот же выбор. Последующий пользовательский RESET использует настройки сессии.
- Значения `INTEGER`, `index`, `minCapacity` и `hashCodeOverride` задаются числами
  в диапазоне Java int. Ключ `COLLISION` требует непустой строковый ID и
  `hashCodeOverride`. Тип `STRING` требует строковое значение. Для `"NULL"` достаточно поля `type`.
  Кавычки у `"NULL"` отличают enum от YAML null. Для HashMap значение PUT
  задаётся в поле `value` строкой или YAML `null`.
- В каталоге до 64 файлов, по 32 КиБ и 1…64 команды на файл. Обычные учебные
  лимиты движков сохраняются. Сценарий выдаёт не более 1024 шагов. Неизвестные и
  повторные поля, несовместимые аргументы, дополнительные YAML-документы,
  алиасы и явные YAML-теги отклоняются. Preflight выполняет каждое определение
  на отдельных Java-движках с несколькими исходными конструкторами.

| Коллекция | Операции и обязательные поля, кроме `type` |
| --- | --- |
| Обе | `CLEAR`, `RESET` |
| HashMap | `PUT` — `key`, `value`<br>`GET`, `REMOVE` — `key` |
| ArrayList | `ADD`, `INDEX_OF` — `element`<br>`ADD_AT`, `SET_AT` — `index`, `element`<br>`GET_AT`, `REMOVE_AT` — `index`<br>`ENSURE_CAPACITY` — `minCapacity`<br>`TRIM_TO_SIZE` |

По умолчанию `capture: ALL` сохраняет всю последовательность.
Локальные split используют `capture: LAST`. Подготовка выполняется в том же
движке, история получает трассу последней операции с её `before`.
Поле `focus` задаёт `event` и `context` для перехода к первому кадру,
у которого совпадают `event` и `details.context`. Preflight проверяет наличие такого кадра.

## Локальные split

Из корня, после установки зависимостей по [README](../README.md#быстрый-запуск):

```bash
./mvnw -pl backend spring-boot:run \
  -Dspring-boot.run.profiles=local-scenarios \
  -Dspring-boot.run.additional-classpath-elements="$PWD/backend/src/dev/resources" \
  -Dspring-boot.run.arguments=--server.address=127.0.0.1
```

В другом терминале запустите `npm --prefix frontend run dev` и откройте
[локальный интерфейс](http://127.0.0.1:5173/). Для появления обоих split нужны
и профиль, и ресурсы из `backend/src/dev/resources`. Обычный запуск их отключает,
а release JAR не содержит этих ресурсов. Порядок ручной проверки кадров описан
в [инструкции #55](verification/hashmap-physical-identity.md#local-manual-reproduction-never-published).
