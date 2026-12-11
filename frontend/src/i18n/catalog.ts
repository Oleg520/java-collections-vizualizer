import { fieldRu, fieldEn } from "./fields";
import { errorRu, errorEn } from "./errorCatalog";
import { uiRu, uiEn } from "./ui";
/** UI text only. Java identifiers and user values never pass through this catalog. */
export const ru = {
  ...uiRu,
  "linked.operations": "Операции LinkedList",
  "linked.removeObject":
    "Удаляет первое совпадение по значению и возвращает boolean.",
  "linked.description":
    "Проследите двусвязную цепочку, переходы по prev и next и обновление соседних ссылок.",
  "linked.chain": "Двусвязная цепочка",
  "linked.empty": "Список пуст",
  "linked.nodeCount": "Поле LinkedList.size",
  "linked.zoomIn": "Увеличить масштаб",
  "linked.zoomOut": "Уменьшить масштаб",
  "linked.zoomReset": "Вернуть масштаб 100%",
  "linked.locate": "К активному узлу",
  "linked.detachedNodeLabel": "Отсоединённый узел #{id}, значение {value}",
  "linked.stagedNodeLabel": "Новый узел #{id}, значение {value}",
  "linked.physicalNodeLabel": "Узел #{id}, значение {value}",
  "linked.nodeLabel": "Узел #{id}, индекс {index}, значение {value}",
  "linked.close": "Закрыть сведения об узле",
  "linked.follow": "Перейти по {link} к узлу #{id}",
  "linked.operationNote": "Java исполняет операцию и фиксирует результат.",
  "linked.traversalNote":
    "Индексный обход начинает с first в первой половине и с last во второй.",
  "linked.indexNote":
    "Проверка допустимого индекса и чтение значения найденного узла.",
  "linked.searchNote":
    "indexOf и remove(Object) идут от first, lastIndexOf идёт от last. null сравнивается отдельно.",
  "linked.constructorNote":
    "Поля нового узла равны null. Конструктор записывает item, next и prev по порядку.",
  "linked.mutationNote":
    "Кадр показывает согласованные изменения ссылок, концов цепочки или значения.",

  emptySlot: "пусто",
  entryCount: "{count} записей",
  "entryCount.one": "{count} запись",
  "entryCount.few": "{count} записи",
  "entryCount.many": "{count} записей",
  "entryCount.other": "{count} записи",
  scenarioDone: "{count} записей · готово",
  "scenarioDone.one": "{count} запись · готово",
  "scenarioDone.few": "{count} записи · готово",
  "scenarioDone.many": "{count} записей · готово",
  "scenarioDone.other": "{count} записи · готово",

  memoryView: "ПАМЯТЬ",
  rbTree: "КЧ-ДЕРЕВО",
  physicalObjects: "ФИЗИЧЕСКИЕ ОБЪЕКТЫ",
  linkedList: "СВЯЗНЫЙ СПИСОК",
  splitLabel: "РАЗДЕЛЕНИЕ",
  bucketLabel: "бакет",
  diagramLab: "Лаборатория {name}",

  ...fieldRu,
  listNode: "список",
  redNode: "красный",
  blackNode: "чёрный",
  outsideChainSuffix: ", вне цепочки",
  outsideFocusSuffix: ", вне фокуса",
  emptyBucket: "пустой",
  rangeSourceSuffix: "; источник диапазона",
  rangeTargetSuffix: "; приёмник диапазона",

  ...errorRu,
  nodeTitle: "УЗЕЛ",
  language: "Язык интерфейса",
  pause: "Пауза",
  play: "Воспроизвести",
  events: "События",
  algorithm: "Алгоритм",
  executionTrace: "ТРАССИРОВКА ВЫПОЛНЕНИЯ",
  playing: "ВОСПРОИЗВЕДЕНИЕ",
  paused: "ПАУЗА",
  title: "Java Collections Visualizer — лаборатория коллекций",
  description:
    "Интерактивная лаборатория Java HashMap, ArrayList и LinkedList: коллизии, деревья, массивы и двусвязные цепочки шаг за шагом.",
} as const;
export type MessageKey = keyof typeof ru;
export type Catalog = { [K in MessageKey]: string };
export const en: Catalog = {
  ...uiEn,
  "linked.operations": "LinkedList operations",
  "linked.removeObject":
    "Removes the first matching value and returns a boolean.",
  "linked.description":
    "Follow the doubly linked chain, its prev and next links, and updates to neighboring nodes.",
  "linked.chain": "Doubly linked chain",
  "linked.empty": "The list is empty",
  "linked.nodeCount": "The LinkedList.size field",
  "linked.zoomIn": "Zoom in",
  "linked.zoomOut": "Zoom out",
  "linked.zoomReset": "Reset zoom to 100%",
  "linked.locate": "Go to active node",
  "linked.detachedNodeLabel": "Detached node #{id}, value {value}",
  "linked.stagedNodeLabel": "New node #{id}, value {value}",
  "linked.physicalNodeLabel": "Node #{id}, value {value}",
  "linked.nodeLabel": "Node #{id}, index {index}, value {value}",
  "linked.close": "Close node details",
  "linked.follow": "Follow {link} to node #{id}",
  "linked.operationNote": "Java executes the operation and commits the result.",
  "linked.traversalNote":
    "Indexed traversal starts at first in the first half and at last in the second.",
  "linked.indexNote":
    "Validate the index and read the value of the located node.",
  "linked.searchNote":
    "indexOf and remove(Object) start at first, lastIndexOf starts at last. Null uses a separate comparison.",
  "linked.constructorNote":
    "A new node starts with null fields. The constructor writes item, next, and prev in order.",
  "linked.mutationNote":
    "A consistent frame shows changes to links, endpoints, or the value.",

  emptySlot: "empty",
  entryCount: "{count} entries",
  "entryCount.one": "{count} entry",
  "entryCount.few": "{count} entries",
  "entryCount.many": "{count} entries",
  "entryCount.other": "{count} entries",
  scenarioDone: "{count} entries \u00b7 done",
  "scenarioDone.one": "{count} entry \u00b7 done",
  "scenarioDone.few": "{count} entries \u00b7 done",
  "scenarioDone.many": "{count} entries \u00b7 done",
  "scenarioDone.other": "{count} entries \u00b7 done",

  memoryView: "MEMORY VIEW",
  rbTree: "RB TREE",
  physicalObjects: "PHYSICAL OBJECTS",
  linkedList: "LINKED LIST",
  splitLabel: "SPLIT",
  bucketLabel: "bucket",
  diagramLab: "{name} Lab",

  ...fieldEn,
  listNode: "list",
  redNode: "red",
  blackNode: "black",
  outsideChainSuffix: ", outside chain",
  outsideFocusSuffix: ", outside focus",
  emptyBucket: "empty",
  rangeSourceSuffix: "; source range",
  rangeTargetSuffix: "; destination range",

  ...errorEn,
  nodeTitle: "NODE",
  language: "Interface language",
  pause: "Pause",
  play: "Play",
  events: "Events",
  algorithm: "Algorithm",
  executionTrace: "EXECUTION TRACE",
  playing: "PLAYING",
  paused: "PAUSED",
  title: "Java Collections Visualizer — Collections Lab",
  description:
    "An interactive Java HashMap, ArrayList, and LinkedList lab: collisions, trees, arrays, and doubly linked chains, step by step.",
};
