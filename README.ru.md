# Java Collections Visualizer

[English](README.md) · **[Live demo](https://visualizer.devport.ru)**

Интерактивная лаборатория Java HashMap, ArrayList и LinkedList: выполняйте операции и наблюдайте
цепочки, деревья, внутренние массивы, сдвиги, расширение буферов и двусвязные списки.

**[Открыть приложение](https://visualizer.devport.ru)** ·
[Контракт API](docs/API.md) ·
[Архитектура](docs/ARCHITECTURE.md)

Это **учебная инструментированная реализация, ориентированная на OpenJDK 21**.
Она исполняет алгоритм на Java и создаёт события непосредственно в ходе выполнения.
Приватные объекты `java.util.HashMap`, `java.util.ArrayList` и `java.util.LinkedList` в JVM не наблюдаются и через рефлексию не читаются.

![HashMap](docs/screenshots/hashmap.png)

## Возможности

- LinkedList: индексные операции, поиск в обе стороны, операции на обоих концах, удаление по значению, clear и reset. Видны отдельные изменения ссылок, значений и размера. String, Integer, null и восемь сценариев.
- ArrayList: `add`, `add(index)`, `get`, `set`, `remove(index)`, `indexOf`, `clear`, `reset`, `ensureCapacity`, `trimToSize`; String, Integer, null и девять сценариев.
- Переключение коллекций создаёт пустую структуру в том же изолированном слоте сессии. Для ArrayList доступен выбор конструктора: default, explicit-zero и положительная ёмкость.
- Операции HashMap `put`, `get`, `remove`, `clear`, `reset`; String, Integer, null и учебные ключи с заданным hashCode.
- Коллизии, resize/split, treeification и балансировка красно-чёрного дерева; девять готовых сценариев.
- Пошаговое воспроизведение последней операции или полного сценария, перемотка и выбор скорости.
- SVG-диаграмма с масштабированием и мобильным интерфейсом.
- Изолированные сессии с TTL, revision и ограничениями нагрузки.

![ArrayList](docs/screenshots/arraylist.png)

![LinkedList](docs/screenshots/linkedlist.png)

## Технологии и архитектура

| Каталог | Назначение |
|---|---|
| `core/` | Java 21: инструментированные HashMap, ArrayList и LinkedList, события и неизменяемые снимки |
| `backend/` | Spring Boot: REST API, сессии, compact trace и ограничения запросов |
| `frontend/` | React, TypeScript, Vite, Tailwind CSS, Motion и SVG |
| `scripts/` | Git-версионирование, упаковка артефактов и локальные измерения |

Java исполняет алгоритм и формирует trace; React размещает узлы и воспроизводит
готовые снимки. Перемотка не вызывает API и не меняет состояние коллекции.

## Быстрый запуск

Нужны **JDK 21**, **Node.js 22.12+ из ветки 22 или Node.js 24+**, npm,
Git и POSIX shell (`sh`). Maven Wrapper сам скачает Maven 3.9.11;
отдельно устанавливать Maven не нужно. Первый запуск требует сети для зависимостей.
Windows: используйте WSL или Git Bash; для `mvnw.cmd` также нужен `sh` в PATH.
JDK выбирается через `JAVA_HOME` либо `java` в PATH.

Установите зависимости из корня проекта:

```bash
git clone https://github.com/Oleg520/java-collections-vizualizer.git
cd java-collections-vizualizer
./mvnw -B clean install -DskipTests
npm --prefix frontend ci
```

Maven собирает оба модуля и устанавливает родительский POM и `core` в локальный
Maven repository: они нужны для отдельного запуска `backend`.
Все зависимости доступны публично. Настройки, секреты и дополнительные
Spring-профили для локального запуска не нужны: используются defaults приложения.

В первом терминале из корня проекта:

```bash
./mvnw -pl backend spring-boot:run
```

Во втором терминале из корня проекта:

```bash
npm --prefix frontend run dev
```

Откройте **http://127.0.0.1:5173**. Vite проксирует `/api` на `http://127.0.0.1:8080`.
Проверка backend: `curl --fail http://127.0.0.1:8080/api/v1/health`.
Остановить каждый процесс можно через Ctrl+C. Изменения frontend подхватывает Vite.
После изменений Java остановите backend, пересоберите оба модуля и запустите его снова:

```bash
./mvnw -B clean install -DskipTests
./mvnw -pl backend spring-boot:run
```

Повторный `install` обновляет в том числе изменённый `core`.
Не добавляйте `-am` к `spring-boot:run`: Maven попытается запустить также
родительский модуль и `core`, в которых нет Spring Boot main-класса.

Сборка использует Git checkout и точные теги; ZIP исходников не подходит.
После смены коммита или тегов повторите `clean install`: Git определяет версии
всех модулей, поэтому зависимости предыдущего коммита не подходят.
Если порт занят, остановите прежний процесс. Параметры API описаны в
[API security](docs/API_SECURITY.md), локальная диагностика — в
[Observability](docs/OBSERVABILITY.md).

Новые сценарии добавляются [YAML-файлом в backend](docs/SCENARIOS.md). Обычный
локальный запуск показывает тот же каталог, что и production JAR.

## Проверка

```bash
./mvnw -B clean verify
npm --prefix frontend run build
npm --prefix frontend test
npm --prefix frontend run format:check
python3 -m unittest discover -s scripts/tests -v
```

Команды выполняются из корня после установки зависимостей.
`verify` запускает Java-тесты и собирает исполняемый backend JAR.
Python 3.12+ нужен для проверок релизных контрактов и упаковки.
Для предварительного сжатия релизной статики и его тестов нужен CLI `zstd`.
Автоматические браузерные тесты удалены в #76; визуальная приёмка проводится
вручную на локальном стенде. Проверки Java, API, Vitest и образа сохранены.
[Проверки и измерения](docs/TESTING.md) · [CI/CD и выпуск](docs/CI_CD.md).

### Форматирование исходников

Java: придерживайтесь существующего стиля и `.editorconfig`; обязательного
автоматического форматтера в Maven и CI нет.

Frontend: Verify проверяет Prettier только для изменённых файлов. Чтобы
локально применить форматирование ко всему frontend, выполните из корня:

```bash
npm --prefix frontend run format
```

Проверьте diff перед коммитом; не включайте несвязанные изменения. Для проверки
без изменения файлов используйте `npm --prefix frontend run format:check`.
Подробнее: [CONTRIBUTING.md](CONTRIBUTING.md#source-formatting).

## Отдельный статический hosting

Для отдельного статического hosting задайте `VITE_API_URL` до сборки frontend
и точные `ALLOWED_ORIGINS` у backend. Локально оставьте
[frontend/.env.example](frontend/.env.example) без изменений; копировать его
не требуется. [Настройки preview и релизных артефактов](docs/RELEASE_ARTIFACTS.md).

## Ограничения

HashMap: до 128 записей и 512 учебных ID на сессию, load factor 0.75.
ArrayList: до 128 элементов, 256 выделенных ячеек, значение до 128 UTF-16 code units.
LinkedList: до 128 узлов, значение до 128 UTF-16 code units.
Это учебные лимиты. Стратегия роста — деталь OpenJDK 21, не гарантия Java API.
Сессии хранятся в памяти одного backend и теряются при перезапуске.
Последняя trace хранится в памяти вкладки и теряется при перезагрузке страницы.

## Документация

- [Архитектура, сценарии и тонкости OpenJDK](docs/ARCHITECTURE.md)
- [Контракт API](docs/API.md) и [OpenAPI](docs/openapi.yml)
- [Ограничения API и доверие proxy](docs/API_SECURITY.md)
- [CI/CD](docs/CI_CD.md) и [CHANGELOG](CHANGELOG.md)
- [Проверки](docs/TESTING.md) и [результаты измерений](docs/verification/README.md)
- [Надёжность](docs/RELIABILITY.md) и [направление развития архитектуры](docs/ARCHITECTURE_VISION.md)
- [Версионирование](docs/VERSIONING.md) и [контракт артефактов](docs/RELEASE_ARTIFACTS.md)
- [Участие в разработке](CONTRIBUTING.md)
- [Мобильный интерфейс](docs/hashmap-mobile.png)

## Исходник и лицензия

Алгоритмы адаптированы из [OpenJDK 21 HashMap.java](https://github.com/openjdk/jdk21u/blob/3f3a1f534b7f2f5be6d7ded9d9832fa9394e763c/src/java.base/share/classes/java/util/HashMap.java).
ArrayList адаптирован из тега [jdk-21.0.5+11](https://github.com/openjdk/jdk21u/blob/jdk-21.0.5%2B11/src/java.base/share/classes/java/util/ArrayList.java).
LinkedList адаптирован из того же тега [jdk-21.0.5+11](https://github.com/openjdk/jdk21u/blob/jdk-21.0.5%2B11/src/java.base/share/classes/java/util/LinkedList.java).
Самостоятельно написанные код, документация и скрипты JCV распространяются
по MIT. Три файла на основе OpenJDK, включая изменения JCV, сохраняют
GPL-2.0-only WITH Classpath-exception-2.0. Границы лицензий указаны в
[LICENSE](LICENSE), источники и сведения о браузерной сборке (`/licenses.txt`)
в [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
