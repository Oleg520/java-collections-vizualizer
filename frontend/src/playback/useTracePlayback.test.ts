import { describe, expect, it } from "vitest";
import type { Trace } from "../api/types/index";
import { initialPlayback, updatePlayback } from "./useTracePlayback";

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

describe("latest trace playback", () => {
  it("replaces a playing trace and ignores its queued timer", () => {
    const first = updatePlayback(initialPlayback, {
      type: "accept",
      trace: trace("first"),
    });
    const latest = trace("second");
    const replacement = updatePlayback(first, {
      type: "accept",
      trace: latest,
    });

    expect(replacement).toMatchObject({
      trace: latest,
      cursor: 0,
      playing: true,
    });
    expect(replacement.trace).toBe(latest);
    expect(
      updatePlayback(replacement, { type: "tick", scheduled: first }),
    ).toBe(replacement);
    expect(
      updatePlayback(replacement, { type: "tick", scheduled: replacement }),
    ).toMatchObject({
      cursor: 1,
      playing: false,
      navigation: "play",
    });
  });

  it("seeks across a full scenario, pauses, and replays from the first constituent operation", () => {
    const first = trace("first");
    const second = trace("second");
    const scenario: Trace = {
      ...second,
      operation: { type: "SCENARIO", key: null, value: "example" },
      steps: [...first.steps, ...second.steps].map((step, index) => ({
        ...step,
        index,
      })),
    };
    const accepted = updatePlayback(initialPlayback, {
      type: "accept",
      trace: scenario,
    });
    const middle = updatePlayback(accepted, {
      type: "navigate",
      cursor: 1,
      navigation: "step",
    });
    expect(middle).toMatchObject({
      cursor: 1,
      playing: false,
      navigation: "step",
    });
    expect(middle.trace?.steps[middle.cursor]).toBe(scenario.steps[1]);

    const end = updatePlayback(middle, {
      type: "navigate",
      cursor: 100,
      navigation: "seek",
    });
    expect(end.cursor).toBe(3);
    const replay = updatePlayback(end, { type: "toggle" });
    expect(replay).toMatchObject({
      cursor: 0,
      playing: true,
      navigation: "seek",
    });
    const paused = updatePlayback(replay, { type: "pause" });
    expect(updatePlayback(paused, { type: "tick", scheduled: replay })).toBe(
      paused,
    );
    expect(
      updatePlayback(paused, {
        type: "navigate",
        cursor: -1,
        navigation: "seek",
      }).cursor,
    ).toBe(0);
    expect(updatePlayback(paused, { type: "toggle" }).trace).toBe(scenario);
  });

  it("clears playback while preserving speed and ignores callbacks from before the reset", () => {
    const accepted = updatePlayback(initialPlayback, {
      type: "accept",
      trace: trace("first"),
    });
    const faster = updatePlayback(accepted, { type: "speed", speed: 4 });
    expect(updatePlayback(faster, { type: "tick", scheduled: accepted })).toBe(
      faster,
    );
    const cleared = updatePlayback(faster, { type: "reset" });

    expect(cleared.trace).toBeUndefined();
    expect(cleared).toMatchObject({
      cursor: 0,
      playing: false,
      speed: 4,
      navigation: "seek",
    });
    expect(updatePlayback(cleared, { type: "tick", scheduled: faster })).toBe(
      cleared,
    );
    expect(updatePlayback(cleared, { type: "toggle" })).toBe(cleared);
    expect(
      updatePlayback(cleared, { type: "accept", trace: trace("fresh") }).speed,
    ).toBe(4);
  });
});
