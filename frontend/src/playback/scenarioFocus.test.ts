import { expect, it } from "vitest";
import type { Scenario, Step, Trace } from "../api/types";
import { scenarioFocusIndex } from "./scenarioFocus";

const scenario: Scenario = {
  id: "new-example",
  title: "Example",
  description: "Example description",
  focus: { event: "TREE_DIRECTION", context: "TREEIFY" },
};
const snapshot: Trace["before"] = {
  phase: "COMMITTED",
  size: 0,
  capacity: 0,
  threshold: 0,
  loadFactor: 0.75,
  pendingCapacity: 0,
  buckets: [],
  pendingBuckets: [],
};
const steps: Step[] = [
  ["TREE_DIRECTION", "INSERT"],
  ["TREEIFY_STARTED", "TREEIFY"],
  ["TREE_DIRECTION", "TREEIFY"],
].map(([event, context], index) => ({
  index,
  event,
  operation: { type: "PUT", key: null, value: null },
  stage: "tree",
  message: event,
  details: { context },
  snapshot,
}));
const trace: Trace = {
  schemaVersion: 2,
  collection: "HASH_MAP",
  operation: { type: "SCENARIO", key: null, value: scenario.id },
  result: { found: false, previousValue: null, value: null },
  before: snapshot,
  committed: snapshot,
  steps,
};

it("finds the first matching Java frame in live or historical traces", () => {
  expect(scenarioFocusIndex(trace, [scenario])).toBe(2);
  expect(
    scenarioFocusIndex({ ...trace, steps: steps.slice(1) }, [scenario]),
  ).toBe(1);
});

it("suppresses the jump when the legacy catalog or the trace has no target", () => {
  expect(scenarioFocusIndex(trace, [{ ...scenario, focus: undefined }])).toBe(
    -1,
  );
  expect(
    scenarioFocusIndex({ ...trace, steps: steps.slice(0, 2) }, [scenario]),
  ).toBe(-1);
  expect(scenarioFocusIndex(trace, [])).toBe(-1);
});
