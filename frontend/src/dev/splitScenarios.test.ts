import { afterEach, describe, expect, it, vi } from "vitest";
import { api, ApiError } from "../api/api";
import type { Operation, Session, SessionTrace } from "../api/types";
import { SessionConnection } from "../session/sessionConnection";
import { localSplits } from "./splitScenarios";

const original: Session = {
  schemaVersion: 2,
  id: "split-test",
  collection: "HASH_MAP",
  revision: 0,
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
};

function reply(session: Session, operation: Operation): SessionTrace {
  return {
    schemaVersion: 2,
    sessionId: session.id,
    revision: session.revision + 1,
    trace: {
      schemaVersion: 2,
      collection: "HASH_MAP",
      operation,
      result: { found: false, previousValue: null, value: null },
      before: session.state,
      committed: session.state,
      steps: [],
    },
  };
}

function fixture() {
  const transport = {
    create: vi.fn(async () => original),
    reset: vi.fn(async () => original),
    get: vi.fn(async () => ({ ...original, revision: 1 })),
  };
  const connection = new SessionConnection(transport);
  connection.session = original;
  const scenario = vi
    .spyOn(api, "scenario")
    .mockImplementation(async (session, name) =>
      reply(session, { type: "SCENARIO", key: null, value: name }),
    );
  const command = vi
    .spyOn(api, "command")
    .mockImplementation(async (session, operation) =>
      reply(session, operation),
    );
  return { connection, transport, scenario, command };
}

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe("local split preparation", () => {
  it.each([
    ["local-split-6-7", 6],
    ["local-split-2-7", 2],
  ] as const)("reuses one session for %s", async (name, low) => {
    vi.useFakeTimers();
    const { connection, transport, scenario, command } = fixture();
    const result = localSplits.run(name, connection, () => true);
    await vi.runAllTimersAsync();
    const trace = await result;
    expect(scenario).toHaveBeenCalledWith(original, "treeify");
    expect(command).toHaveBeenCalledTimes(50);
    expect(command.mock.calls[0][1].type).toBe("CLEAR");
    const puts = command.mock.calls.slice(1).map(([, operation]) => operation);
    const lowKeys = puts.filter((op) => op.key?.hashCodeOverride === 1);
    const highKeys = puts.filter((op) => op.key?.hashCodeOverride === 65);
    expect(lowKeys).toHaveLength(low);
    expect(highKeys).toHaveLength(7);
    expect(command.mock.calls.map(([session]) => session.revision)).toEqual(
      Array.from({ length: 50 }, (_, index) => index + 1),
    );
    expect(transport.create).not.toHaveBeenCalled();
    expect(transport.reset).not.toHaveBeenCalled();
    expect(trace.trace.operation).toEqual({
      type: "SCENARIO",
      key: null,
      value: name,
    });
    expect(connection.session?.revision).toBe(51);
  });

  it("stops preparation when a collection switch invalidates it", async () => {
    vi.useFakeTimers();
    const { connection, scenario, command } = fixture();
    let active = true;
    scenario.mockImplementationOnce(async (session) => {
      active = false;
      return reply(session, { type: "SCENARIO", key: null, value: "treeify" });
    });
    const result = localSplits.run("local-split-6-7", connection, () => active);
    const assertion = expect(result).rejects.toMatchObject({
      key: "errors.localStopped",
    });
    await vi.runAllTimersAsync();
    await assertion;
    expect(command).not.toHaveBeenCalled();
  });

  it("reconciles a lost command response and stops subsequent writes", async () => {
    vi.useFakeTimers();
    const { connection, transport, command } = fixture();
    command.mockRejectedValueOnce(new ApiError("lost", 0, "NETWORK_ERROR"));
    const result = localSplits.run("local-split-2-7", connection, () => true);
    const assertion = expect(result).rejects.toThrow("lost");
    await vi.runAllTimersAsync();
    await assertion;
    expect(command).toHaveBeenCalledTimes(1);
    expect(transport.get).toHaveBeenCalledTimes(1);
    expect(transport.create).not.toHaveBeenCalled();
    expect(connection.session?.id).toBe(original.id);
  });
});
