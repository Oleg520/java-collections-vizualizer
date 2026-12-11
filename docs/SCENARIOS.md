# Каталог сценариев

Чтобы добавить сценарий из поддерживаемых операций, создайте один файл
`backend/src/main/resources/scenarios/<group>/<id>.yaml`, где группа —
`hashmap`, `arraylist` или `linkedlist`, и пересоберите backend.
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
  Для обоих языков обязательны `title` и `description`.
- `constructor` обязателен. `DEFAULT` без `capacity` выбирает обычный конструктор.
  `EXPLICIT` требует ёмкость 16, 32 или 64 для HashMap и целую ёмкость от 0 до 256 для ArrayList.
  Для LinkedList доступен только `DEFAULT`.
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
| Все | `CLEAR`, `RESET` |
| HashMap | `PUT` — `key`, `value`<br>`GET`, `REMOVE` — `key` |
| ArrayList | `ADD`, `INDEX_OF` — `element`<br>`ADD_AT`, `SET_AT` — `index`, `element`<br>`GET_AT`, `REMOVE_AT` — `index`<br>`ENSURE_CAPACITY` — `minCapacity`<br>`TRIM_TO_SIZE` |
| LinkedList | `ADD`, `INDEX_OF`, `LAST_INDEX_OF`, `REMOVE_OBJECT`, `ADD_FIRST`, `ADD_LAST` — `element`<br>`ADD_AT`, `SET_AT` — `index`, `element`<br>`GET_AT`, `REMOVE_AT` — `index`<br>`GET_FIRST`, `GET_LAST`, `REMOVE_FIRST`, `REMOVE_LAST` |

Трасса начинается с исходного снимка сессии и включает RESET и все операции
из определения. Запуск для локальной проверки описан в [README](../README.ru.md#быстрый-запуск).
