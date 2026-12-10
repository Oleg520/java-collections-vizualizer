import { expect, it } from "vitest";
import type { LinkedNode } from "../types";
import { routeAt } from "../../features/linkedlist/presentation";
import { decodeTrace, type CompactLinkedTrace } from "./decodeTrace";

function wire(): CompactLinkedTrace {
  const operation = { type: "INDEX_OF", key: null, value: null } as const;
  const frame = {
    collection: "LINKED_LIST",
    phase: "WORKING",
    topologyRef: 0,
  } as const;
  const committed = { ...frame, phase: "COMMITTED" } as const;
  const nodePool: LinkedNode[] = [
    { id: 8, prev: null, next: 4, element: { type: "NULL", value: null } },
    { id: 4, prev: 8, next: null, element: { type: "STRING", value: "null" } },
  ];
  return {
    encoding: "linked-frames-v1",
    schemaVersion: 1,
    sessionId: "linked-session",
    revision: 3,
    nodePool,
    topologyPool: [{ size: 2, first: 8, last: 4, nodeRefs: [0, 1] }],
    trace: {
      schemaVersion: 1,
      collection: "LINKED_LIST",
      operation,
      result: {
        kind: "INT",
        intValue: -1,
        found: false,
        value: null,
        previousValue: null,
      },
      before: committed,
      committed,
      steps: [
        { event: "OPERATION_STARTED", details: {} },
        { event: "LINKED_START", details: { nodeId: 8 } },
        {
          event: "LINKED_HOP",
          details: { fromNodeId: 8, nodeId: 4, direction: "next" },
        },
        {
          event: "LINKED_HOP",
          details: { fromNodeId: 4, nodeId: null, direction: "next" },
        },
        { event: "OPERATION_COMPLETED", details: {} },
      ].map(({ event, details }, index) => ({
        index,
        event,
        details,
        operation,
        message: "",
        stage: "traversal",
        snapshot: index === 4 ? committed : frame,
      })),
    },
  };
}

it("reuses node versions and highlights only steps up to the displayed frame", () => {
  const response = wire();
  const { trace } = decodeTrace(response);
  expect(trace.committed).toEqual({
    collection: "LINKED_LIST",
    phase: "COMMITTED",
    size: 2,
    first: 8,
    last: 4,
    nodes: response.nodePool,
  });
  const a = trace.steps[1].snapshot;
  const b = trace.steps[2].snapshot;
  expect("nodes" in a && "nodes" in b && a.nodes === b.nodes).toBe(true);
  expect(routeAt(trace, 4)).toMatchObject({
    active: 4,
    visited: new Set([4, 8]),
    hops: new Set(["4:next:null", "8:next:4"]),
  });
  expect(routeAt(trace, 1)).toMatchObject({
    active: 8,
    visited: new Set([8]),
    hops: new Set(),
  });
  expect(routeAt(trace, 0).active).toBeUndefined();
});

it("rejects wire versions, dangling references and nonreciprocal neighbors", () => {
  const version = wire();
  version.schemaVersion = 2;
  expect(() => decodeTrace(version)).toThrow();
  const pool = wire();
  pool.topologyPool[0].nodeRefs[1] = -1;
  expect(() => decodeTrace(pool)).toThrow();
  const chain = wire();
  chain.nodePool[1].prev = null;
  expect(() => decodeTrace(chain)).toThrow();
});
