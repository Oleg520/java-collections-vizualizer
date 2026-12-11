import { validatePhysicalSnapshot } from "./trace/hashmap";
import { validateLinkedSnapshot } from "./trace/linkedlist";
import { isArray, isHashMap, isLinked } from "./types";
import {
  decodeTrace,
  type CompactArrayTrace,
  type CompactLinkedTrace,
  type CompactSessionTrace,
} from "./trace/decodeTrace";
import type {
  CollectionType,
  Operation,
  Scenario,
  Session,
} from "./types/index";
const base = (import.meta.env.VITE_API_URL ?? "").replace(/\/$/, "");
export class ApiError extends Error {
  constructor(
    message: string,
    public status: number,
    public code: string,
    public retryAt = 0,
    public reason?: string,
    public params?: Record<string, unknown>,
  ) {
    super(message);
  }
}
export function retryDeadline(value: string | null, now = Date.now()): number {
  if (!value) return 0;
  const seconds = /^\d+$/.test(value.trim()) ? Number(value) : NaN;
  const deadline = Number.isFinite(seconds)
    ? now + seconds * 1000
    : Date.parse(value);
  return Number.isFinite(deadline) ? Math.max(now, deadline) : 0;
}

function apiMessage(status: number, code: string, message: unknown): string {
  if (status === 409)
    return "Состояние изменилось. Получаем актуальную версию; команда не повторяется.";
  if (code === "SESSION_NOT_FOUND")
    return "Сессия истекла или Java-сервис перезапущен. Создайте новую сессию. Прежнее состояние сервера недоступно.";
  if (status === 429)
    return code === "CLIENT_SESSION_LIMIT"
      ? "Достигнут лимит активных сессий. Дождитесь освобождения сессий; команда не выполнена."
      : "Слишком много запросов или Java-сервис занят. Подождите перед следующим действием; команда не выполнена.";
  if (status === 503)
    return code === "SESSION_LIMIT"
      ? "Java-сервис занят: достигнут лимит сессий. Попробуйте подключиться позже."
      : "Java-сервис временно недоступен. Обновите состояние перед продолжением.";
  if (status === 404)
    return "Маршрут API недоступен. Проверьте совместимость версий frontend/backend и адрес API. Существующая сессия сохранена.";
  return typeof message === "string"
    ? message
    : `Ошибка API: ${status}. Попробуйте обновить состояние.`;
}

async function request<T>(path: string, data?: unknown): Promise<T> {
  try {
    const response = await fetch(`${base}/api/v1${path}`, {
      method: data === undefined ? "GET" : "POST",
      headers:
        data === undefined ? undefined : { "Content-Type": "application/json" },
      body: data === undefined ? undefined : JSON.stringify(data),
      signal: AbortSignal.timeout(15000),
    });
    // The same deadline covers headers AND the response body.
    const retryAt = retryDeadline(response.headers.get("Retry-After"));
    let body: string;
    try {
      body = await response.text();
    } catch (error) {
      // Known HTTP rejection headers remain useful even when its body is lost.
      if (!response.ok)
        throw new ApiError(
          apiMessage(response.status, "HTTP_ERROR", null),
          response.status,
          "HTTP_ERROR",
          retryAt,
        );
      throw error;
    }
    let payload;
    try {
      payload = JSON.parse(body);
    } catch {
      payload = null;
    }
    if (!response.ok) {
      const code =
        typeof payload?.code === "string" ? payload.code : "HTTP_ERROR";
      throw new ApiError(
        apiMessage(response.status, code, payload?.message),
        response.status,
        code,
        retryAt,
        typeof payload?.reason === "string" ? payload.reason : undefined,
        payload?.params &&
        typeof payload.params === "object" &&
        !Array.isArray(payload.params)
          ? payload.params
          : undefined,
      );
    }
    if (payload === null)
      throw new ApiError(
        "API вернул некорректный JSON. Обновите состояние перед продолжением.",
        0,
        "INVALID_RESPONSE",
      );
    return payload as T;
  } catch (error) {
    if (error instanceof ApiError) throw error;
    throw new ApiError(
      "Нет ответа от Java-сервиса. Проверьте соединение и обновите состояние. Результат операции может быть неизвестен; она не будет повторена автоматически.",
      0,
      "NETWORK_ERROR",
    );
  }
}
const versionQuery = (collection: string) =>
  collection === "HASH_MAP" ? "snapshotVersion=2" : "snapshotVersion=1";
// Protocol 2 is accepted by all three collections for reset and recovery reads.
const switchVersionQuery = "snapshotVersion=2";

export class ApiPreflightError extends ApiError {
  constructor(error: ApiError) {
    super(
      error.message,
      error.status,
      error.code,
      error.retryAt,
      error.reason,
      error.params,
    );
  }
}

async function requireCapabilities(...collections: string[]) {
  const hashMap = collections.includes("HASH_MAP");
  const linkedList = collections.includes("LINKED_LIST");
  if (!hashMap && !linkedList) return;
  try {
    const health = await request<{
      hashMapSnapshotVersion?: string;
      linkedListSnapshotVersion?: string;
    }>("/health");
    if (
      (hashMap && health.hashMapSnapshotVersion !== "2") ||
      (linkedList && health.linkedListSnapshotVersion !== "1")
    )
      throw new ApiError(
        "Несовместимый backend. Обновите backend и страницу; команда не отправлена.",
        426,
        "API_VERSION_MISMATCH",
      );
  } catch (error) {
    if (error instanceof ApiError) throw new ApiPreflightError(error);
    throw error;
  }
}

const incompatible = () =>
  new ApiError(
    "Несовместимый ответ API. Обновите состояние.",
    0,
    "INCOMPATIBLE_RESPONSE",
  );

function checkedSession(session: Session, expected?: CollectionType): Session {
  if (expected !== undefined && session.collection !== expected)
    throw incompatible();
  const { state, schemaVersion } = session;
  if (state?.phase !== "COMMITTED") throw incompatible();
  switch (session.collection) {
    case "HASH_MAP":
      if (schemaVersion !== 2 || !isHashMap(state)) throw incompatible();
      validatePhysicalSnapshot(state);
      break;
    case "LINKED_LIST":
      if (schemaVersion !== 1 || !isLinked(state)) throw incompatible();
      validateLinkedSnapshot(state);
      break;
    case "ARRAY_LIST":
      if (schemaVersion !== 1 || !isArray(state)) throw incompatible();
      break;
    default:
      throw incompatible();
  }
  return session;
}

async function mutateTrace(session: Session, path: string, data: object) {
  await requireCapabilities(session.collection);
  const response = await request<
    CompactSessionTrace | CompactArrayTrace | CompactLinkedTrace
  >(
    `/sessions/${session.id}/${path}?encoding=compact&${versionQuery(session.collection)}`,
    { expectedRevision: session.revision, ...data },
  );
  const encoding =
    session.collection === "HASH_MAP"
      ? "node-table-v2"
      : session.collection === "LINKED_LIST"
        ? "linked-frames-v1"
        : "array-frames-v1";
  if (
    response.encoding !== encoding ||
    response.trace?.collection !== session.collection ||
    response.sessionId !== session.id ||
    response.revision !== session.revision + 1
  )
    throw incompatible();
  return decodeTrace(response);
}

export const api = {
  create: async (
    collection: CollectionType = "HASH_MAP",
    initialCapacity?: number,
  ) => {
    await requireCapabilities(collection);
    return checkedSession(
      await request<Session>(`/sessions?${versionQuery(collection)}`, {
        collection,
        initialCapacity,
      }),
      collection,
    );
  },
  reset: async (
    session: Session,
    collection: CollectionType,
    initialCapacity?: number,
  ) => {
    await requireCapabilities(session.collection, collection);
    const response = checkedSession(
      await request<Session>(
        `/sessions/${session.id}/reset?${switchVersionQuery}`,
        {
          expectedRevision: session.revision,
          collection,
          initialCapacity,
        },
      ),
      collection,
    );
    if (
      response.id !== session.id ||
      response.revision !== session.revision + 1
    )
      throw incompatible();
    return response;
  },
  get: async (id: string) => {
    const response = checkedSession(
      await request<Session>(`/sessions/${id}?${switchVersionQuery}`),
    );
    if (response.id !== id) throw incompatible();
    return response;
  },
  scenarios: (collection: CollectionType = "HASH_MAP") =>
    request<Scenario[]>(`/scenarios?collection=${collection}`),
  command: (session: Session, operation: Operation) =>
    mutateTrace(session, "commands", { operation }),
  scenario: (session: Session, name: string) =>
    mutateTrace(session, `scenarios/${name}`, {}),
};
