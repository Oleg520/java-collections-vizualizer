import { describe, expect, it } from "vitest";
import type { Trace } from "../api/types/index";
import { appendTrace, clampTraceCursor, nextHistoryIndex } from "./history";

const snapshot: Trace["before"] = {
  phase: "COMMITTED",
  size: 0,
  capacity: 16,
  threshold: 12,
  loadFactor: 0.75,
  pendingCapacity: 0,
  buckets: [],
  pendingBuckets: [],
};

function trace(value: string): Trace {
  const operation = { type: "PUT" as const, key: null, value };
  return {
    schemaVersion: 2,
    collection: "HASH_MAP",
    operation,
    result: { found: false, previousValue: null, value },
    before: snapshot,
    committed: snapshot,
    steps: ["OPERATION_STARTED", "OPERATION_COMPLETED"].map((event, index) => ({
      index,
      operation,
      event,
      stage: "operation",
      message: event,
      details: {},
      snapshot,
    })),
  };
}

describe("local trace history", () => {
  it("keeps the newest twelve traces without mutating earlier snapshots", () => {
    const traces = Array.from({ length: 15 }, (_, i) => trace(String(i)));
    let history: Trace[] = [];
    for (const next of traces) {
      const previous = history;
      const before = [...history];
      const index = nextHistoryIndex(history.length);
      history = appendTrace(history, next);
      expect(history[index]).toBe(next);
      expect(previous).toEqual(before);
    }
    expect(history).toEqual(traces.slice(3));
    expect(history[0].before).toBe(snapshot);
    expect(history[11].committed).toBe(snapshot);
  });

  it("clamps seeks and replay to the selected trace, not committed state", () => {
    const old = trace("old");
    const latest = trace("latest");
    const history = appendTrace([old], latest);
    expect(clampTraceCursor(-1, history[0])).toBe(0);
    expect(clampTraceCursor(100, history[0])).toBe(1);
    expect(clampTraceCursor(0, history[1])).toBe(0);
    expect(clampTraceCursor(1, history[1])).toBe(1);
    expect(clampTraceCursor(100)).toBe(0);
    expect(history[0]).toBe(old);
    expect(history[1]).toBe(latest);
  });
});
