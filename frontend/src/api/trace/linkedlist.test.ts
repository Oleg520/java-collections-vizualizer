import { expect, it } from "vitest";
import { decodeLinkedTrace, type CompactLinkedTrace } from "./linkedlist";

function fixture(): CompactLinkedTrace {
  const frame = {
    collection: "LINKED_LIST" as const,
    phase: "COMMITTED" as const,
    size: 2,
    capacity: 2,
    first: 1,
    last: 2,
    chainRef: 0,
  };
  return {
    schemaVersion: 1,
    sessionId: "list",
    revision: 1,
    encoding: "linked-frames-v1",
    nodePool: [
      { id: 1, element: { type: "NULL", value: null }, prev: null, next: 2 },
      { id: 2, element: { type: "STRING", value: "x" }, prev: 1, next: null },
    ],
    chainPool: [[0, 1]],
    trace: {
      schemaVersion: 1,
      collection: "LINKED_LIST",
      operation: { type: "ADD", key: null, value: null },
      result: { found: false, previousValue: null, value: null },
      before: frame,
      committed: frame,
      steps: [
        {
          index: 0,
          operation: { type: "ADD", key: null, value: null },
          event: "OPERATION_COMPLETED",
          stage: "operation",
          message: "",
          details: {},
          snapshot: frame,
        },
      ],
    },
  };
}
it("decodes every frame and rejects malformed node and chain references", () => {
  const input = fixture();
  const result = decodeLinkedTrace(input);
  expect(result.trace.committed).toMatchObject({
    nodes: input.nodePool,
    first: 1,
    last: 2,
  });
  expect(result.trace.steps[0].snapshot).toEqual(result.trace.committed);
});
it("rejects out-of-range references and broken backlinks", () => {
  const bad = fixture();
  bad.chainPool[0][1] = 4;
  expect(() => decodeLinkedTrace(bad)).toThrow();
  const broken = fixture();
  broken.nodePool[1].prev = null;
  expect(() => decodeLinkedTrace(broken)).toThrow();
});
