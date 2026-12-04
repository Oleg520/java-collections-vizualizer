import { expect, it } from "vitest";
import type { Scenario, Step, Trace } from "../api/types";
import { scenarioFocusIndex } from "./scenarioFocus";

const scenario: Scenario = {
  id: "new-example",
  title: "Example",
  description: "Example description",
  focus: { event: "TREE_DIRECTION", context: "TREEIFY" },
};
const steps = [
  { event: "TREE_DIRECTION", details: { context: "INSERT" } },
  { event: "TREEIFY_STARTED", details: { context: "TREEIFY" } },
  { event: "TREE_DIRECTION", details: { context: "TREEIFY" } },
] as Step[];
const trace = {
  operation: { type: "SCENARIO", value: scenario.id },
  steps,
} as Trace;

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
