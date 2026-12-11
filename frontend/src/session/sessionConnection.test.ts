import { expect, it, vi } from "vitest";
import { SessionConnection } from "./sessionConnection";
import { ApiError, ApiPreflightError } from "../api/api";
import type { CollectionType, Session, SessionTrace } from "../api/types/index";
const session = (
  collection: CollectionType = "HASH_MAP",
  revision = 0,
  id = "tab",
): Session => ({
  schemaVersion: 1,
  id,
  collection,
  revision,
  expiresInSeconds: 60,
  state: {
    phase: "COMMITTED",
    size: 0,
    capacity: 0,
    threshold: 0,
    loadFactor: 0.75,
    pendingCapacity: 0,
    buckets: [],
    pendingBuckets: [],
  },
});
const transport = () => ({
  create: vi.fn(
    async (collection: CollectionType = "HASH_MAP", _capacity?: number) =>
      session(collection),
  ),
  reset: vi.fn(
    async (s: Session, collection: CollectionType, _capacity?: number) =>
      session(collection, s.revision + 1, s.id),
  ),
  get: vi.fn(async (id: string) => session("HASH_MAP", 10, id)),
});
function deferred<T>() {
  let resolve!: (v: T) => void;
  const promise = new Promise<T>((r) => {
    resolve = r;
  });
  return { promise, resolve };
}
it("uses one slot for repeated switches and new constructor choices", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  await c.change("HASH_MAP", undefined, () => true);
  for (let i = 0; i < 40; i++)
    await c.change(
      i % 2 ? "HASH_MAP" : "ARRAY_LIST",
      i % 2 ? undefined : 0,
      () => true,
    );
  expect(t.create).toHaveBeenCalledTimes(1);
  expect(t.reset).toHaveBeenCalledTimes(40);
  expect(c.session?.revision).toBe(40);
  expect(t.reset.mock.calls.every(([s]) => s.id === "tab")).toBe(true);
  expect(t.reset.mock.calls[0][2]).toBe(0);
});
it("retains an obsolete create reply, coalesces queued switches and serializes reset", async () => {
  const t = transport(),
    c = new SessionConnection(t),
    create = deferred<Session>();
  t.create.mockReturnValueOnce(create.promise);
  const first = c.change("HASH_MAP", undefined, () => true);
  await Promise.resolve();
  const obsolete = c.change("ARRAY_LIST", 0, () => false);
  const latest = c.change("ARRAY_LIST", 5, () => true);
  create.resolve(session());
  await first;
  expect(await obsolete).toBeNull();
  await latest;
  expect(t.create).toHaveBeenCalledTimes(1);
  expect(t.reset).toHaveBeenCalledTimes(1);
  expect(t.reset.mock.calls[0][2]).toBe(5);
  expect(c.session?.collection).toBe("ARRAY_LIST");
});
it("commits an old in-flight command revision before a queued collection change", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  await c.change("HASH_MAP", undefined, () => true);
  const result = deferred<SessionTrace>();
  const command = c.execute(() => result.promise);
  const change = c.change("ARRAY_LIST", undefined, () => true);
  result.resolve({
    schemaVersion: 1,
    sessionId: "tab",
    revision: 7,
    trace: { collection: "HASH_MAP", committed: session().state },
  } as SessionTrace);
  await command;
  await change;
  expect(t.reset.mock.calls[0][0].revision).toBe(7);
  expect(c.session?.revision).toBe(8);
});
it.each([0, 409])(
  "recovers uncertain reset (%s) without retrying or creating a slot",
  async (status) => {
    const t = transport(),
      c = new SessionConnection(t);
    await c.change("HASH_MAP", undefined, () => true);
    t.reset.mockRejectedValueOnce(new ApiError("uncertain", status, "ERROR"));
    t.get.mockResolvedValueOnce(session("ARRAY_LIST", 1));
    await expect(c.change("ARRAY_LIST", 0, () => true)).rejects.toThrow(
      "uncertain",
    );
    expect(t.create).toHaveBeenCalledTimes(1);
    expect(t.reset).toHaveBeenCalledTimes(1);
    expect(c.session?.revision).toBe(1);
    await c.change("HASH_MAP", undefined, () => true);
    expect(t.reset.mock.calls[1][0].revision).toBe(1);
  },
);
it("replaces an expired slot once and does not automatically retry lost creation", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  await c.change("HASH_MAP", undefined, () => true);
  t.reset.mockRejectedValueOnce(
    new ApiError("expired", 404, "SESSION_NOT_FOUND"),
  );
  t.create.mockResolvedValueOnce(session("ARRAY_LIST", 0, "replacement"));
  await c.change("ARRAY_LIST", 0, () => true);
  expect(c.session?.id).toBe("replacement");
  expect(t.create).toHaveBeenCalledTimes(2);
  const lost = transport(),
    other = new SessionConnection(lost);
  lost.create.mockRejectedValueOnce(new ApiError("lost", 0, "NETWORK_ERROR"));
  await expect(other.change("HASH_MAP", undefined, () => true)).rejects.toThrow(
    "lost",
  );
  expect(lost.create).toHaveBeenCalledTimes(1);
  expect(other.session).toBeNull();
});
it("preserves a slot on 429 and never retries a failed mutation", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  await c.change("HASH_MAP", undefined, () => true);
  const request = vi
    .fn()
    .mockRejectedValue(new ApiError("limit", 429, "RATE_LIMITED"));
  await expect(c.execute(request)).rejects.toThrow("limit");
  expect(request).toHaveBeenCalledTimes(1);
  expect(t.get).not.toHaveBeenCalled();
  expect(c.session?.revision).toBe(0);
});

it.each(["HTTP_ERROR", "NOT_FOUND", "UNKNOWN"])(
  "preserves a known UUID when reset returns generic 404 (%s)",
  async (code) => {
    const t = transport(),
      c = new SessionConnection(t);
    await c.change("HASH_MAP", undefined, () => true);
    const original = c.session;
    t.reset.mockRejectedValue(new ApiError("Not Found", 404, code));
    for (let i = 0; i < 3; i++)
      await expect(c.change("ARRAY_LIST", 0, () => true)).rejects.toThrow(
        "совместимость версий",
      );
    expect(c.session).toBe(original);
    expect(t.create).toHaveBeenCalledTimes(1);
    expect(t.reset).toHaveBeenCalledTimes(3);
    expect(t.get).not.toHaveBeenCalled();
  },
);
it.each(["command", "recovery"])(
  "does not retire a UUID on a generic %s 404",
  async (source) => {
    const t = transport(),
      c = new SessionConnection(t);
    await c.change("HASH_MAP", undefined, () => true);
    const original = c.session;
    t.get.mockRejectedValueOnce(
      new ApiError("route missing", 404, "HTTP_ERROR"),
    );
    const error = new ApiError(
      "failed",
      source === "command" ? 404 : 0,
      "HTTP_ERROR",
    );
    await expect(c.execute(() => Promise.reject(error))).rejects.toBe(error);
    expect(c.session).toBe(original);
    t.reset.mockRejectedValueOnce(
      new ApiError("reset unsupported", 404, "HTTP_ERROR"),
    );
    await expect(c.change("ARRAY_LIST", 0, () => true)).rejects.toThrow(
      "совместимость версий",
    );
    expect(t.create).toHaveBeenCalledTimes(1);
  },
);
it("retires a UUID on confirmed expiry during command recovery", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  await c.change("HASH_MAP", undefined, () => true);
  t.get.mockRejectedValueOnce(
    new ApiError("expired", 404, "SESSION_NOT_FOUND"),
  );
  await expect(
    c.execute(() => Promise.reject(new ApiError("lost", 0, "NETWORK_ERROR"))),
  ).rejects.toThrow("lost");
  expect(c.session).toBeNull();
  expect(t.create).toHaveBeenCalledTimes(1);
});

it.each([0, 409, 502, 503])(
  "blocks mutations after %s and failed reconciliation until explicit GET succeeds",
  async (status) => {
    const t = transport(),
      c = new SessionConnection(t);
    await c.change("HASH_MAP", undefined, () => true);
    t.get.mockRejectedValueOnce(new ApiError("offline", 0, "NETWORK_ERROR"));
    const mutation = vi
      .fn()
      .mockRejectedValueOnce(new ApiError("uncertain", status, "ERROR"));
    await expect(c.execute(mutation)).rejects.toThrow("uncertain");
    expect(c.needsRefresh).toBe(true);
    expect(c.session?.id).toBe("tab");
    await expect(c.execute(mutation)).rejects.toMatchObject({
      key: "errors.refreshRequired",
    });
    expect(mutation).toHaveBeenCalledTimes(1);
    await c.refresh();
    expect(c.needsRefresh).toBe(false);
    expect(c.session?.revision).toBe(10);
    expect(t.reset).not.toHaveBeenCalled();
    expect(t.create).toHaveBeenCalledTimes(1);
  },
);

it("honors Retry-After on mutation and recovery GET without queueing automatic work", async () => {
  vi.useFakeTimers();
  try {
    const t = transport(),
      c = new SessionConnection(t);
    await c.change("HASH_MAP", undefined, () => true);
    const mutation = vi
      .fn()
      .mockRejectedValue(new ApiError("busy", 503, "ERROR", Date.now() + 5000));
    await expect(c.execute(mutation)).rejects.toThrow("busy");
    expect(t.get).not.toHaveBeenCalled();
    await expect(c.refresh()).rejects.toThrow("Подождите");
    await expect(c.change("ARRAY_LIST", 0, () => true)).rejects.toThrow(
      "Подождите",
    );
    await vi.advanceTimersByTimeAsync(5000);
    expect(t.get).not.toHaveBeenCalled();
    t.get.mockRejectedValueOnce(
      new ApiError("limit", 429, "RATE_LIMITED", Date.now() + 2000),
    );
    await expect(c.refresh()).rejects.toThrow("limit");
    await expect(c.refresh()).rejects.toThrow("Подождите");
    await vi.advanceTimersByTimeAsync(2000);
    await c.refresh();
    expect(c.needsRefresh).toBe(false);
    expect(t.reset).not.toHaveBeenCalled();
    expect(t.create).toHaveBeenCalledTimes(1);
    expect(mutation).toHaveBeenCalledTimes(1);
  } finally {
    vi.useRealTimers();
  }
});

it("does not turn a queued switch into another creation after a lost create", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  t.create.mockRejectedValueOnce(new ApiError("lost", 0, "NETWORK_ERROR"));
  const initial = c.change("HASH_MAP", undefined, () => true);
  const queued = c.change("ARRAY_LIST", 0, () => true);
  await expect(initial).rejects.toThrow("lost");
  await expect(queued).rejects.toThrow("явным действием");
  expect(t.create).toHaveBeenCalledTimes(1);
  await c.change("ARRAY_LIST", 0, () => true);
  expect(t.create).toHaveBeenCalledTimes(2);
});

it("retains the creation failure guard for user intents delayed before queue entry", async () => {
  const t = transport(),
    c = new SessionConnection(t);
  const intentVersion = c.creationFailure;
  t.create.mockRejectedValueOnce(new ApiError("lost", 0, "NETWORK_ERROR"));
  await expect(c.change("HASH_MAP", undefined, () => true)).rejects.toThrow(
    "lost",
  );
  // The user selected this before failure, but a slow catalog GET delayed queue entry.
  await expect(
    c.change("ARRAY_LIST", 0, () => true, intentVersion),
  ).rejects.toThrow("явным действием");
  expect(t.create).toHaveBeenCalledTimes(1);
  await c.change("ARRAY_LIST", 0, () => true);
  expect(t.create).toHaveBeenCalledTimes(2);
});

it("does not recover or recreate a slot when the health check fails before POST", async () => {
  const t = transport();
  const c = new SessionConnection(t);
  await c.change("HASH_MAP", undefined, () => true);
  const original = c.session;
  for (const [status, code] of [
    [404, "SESSION_NOT_FOUND"],
    [503, "ERROR"],
    [0, "NETWORK_ERROR"],
  ] as const) {
    t.reset.mockRejectedValueOnce(
      new ApiPreflightError(new ApiError("preflight", status, code)),
    );
    await expect(
      c.change("LINKED_LIST", undefined, () => true),
    ).rejects.toThrow("preflight");
    expect(c.session).toBe(original);
    expect(c.needsRefresh).toBe(false);
  }
  expect(t.get).not.toHaveBeenCalled();
  expect(t.create).toHaveBeenCalledTimes(1);
});

it("refreshes a lost LinkedList switch response without sending a second reset", async () => {
  const t = transport();
  const c = new SessionConnection(t);
  await c.change("ARRAY_LIST", undefined, () => true);
  t.reset.mockRejectedValueOnce(new ApiError("lost reset", 0, "NETWORK_ERROR"));
  t.get.mockRejectedValueOnce(new ApiError("offline", 0, "NETWORK_ERROR"));
  await expect(c.change("LINKED_LIST", undefined, () => true)).rejects.toThrow(
    "lost reset",
  );
  expect(c.needsRefresh).toBe(true);
  t.get.mockResolvedValueOnce(session("LINKED_LIST", 1));
  await expect(c.refresh()).resolves.toMatchObject({
    collection: "LINKED_LIST",
    revision: 1,
    id: "tab",
  });
  expect(t.get).toHaveBeenLastCalledWith("tab");
  expect(t.reset).toHaveBeenCalledTimes(1);
  expect(t.create).toHaveBeenCalledTimes(1);
});
