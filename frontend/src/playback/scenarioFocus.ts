import type { Scenario, Trace } from "../api/types";

export function scenarioFocusIndex(
  trace: Trace | undefined,
  scenarios: Scenario[],
): number {
  if (trace?.operation.type !== "SCENARIO") return -1;
  const focus = scenarios.find(
    (item) => item.id === trace.operation.value,
  )?.focus;
  if (!focus) return -1;
  return trace.steps.findIndex(
    (step) =>
      step.event === focus.event && step.details.context === focus.context,
  );
}
