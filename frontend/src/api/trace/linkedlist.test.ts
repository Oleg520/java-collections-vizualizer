import { expect, it } from "vitest";
import { isLinked, type LinkedNode } from "../types";
import {
  linksFor,
  positionsFor,
  traceOperations,
} from "../../features/linkedlist/layout";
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
        { event: "LINKED_START", details: { endpoint: "first", nodeId: 8 } },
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
  expect(
    isLinked(a) &&
      linksFor(a, trace.steps[1]).filter((link) => link.tone === "followed"),
  ).toEqual([{ field: "first", owner: null, target: 8, tone: "followed" }]);
  expect(
    isLinked(b) &&
      linksFor(b, trace.steps[2]).filter((link) => link.tone === "followed"),
  ).toEqual([{ field: "next", owner: 8, target: 4, tone: "followed" }]);
  expect(
    isLinked(b) &&
      linksFor(b, trace.steps[3]).filter((link) => link.tone === "followed"),
  ).toEqual([{ field: "next", owner: 4, target: null, tone: "followed" }]);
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

it("decodes physical states, preserves header changes and requires a complete committed chain", () => {
  const response = wire();
  const { topologyPool, nodePool, trace } = response;
  nodePool.push({
    id: 8,
    prev: null,
    next: null,
    element: { type: "NULL", value: null },
  });
  topologyPool.push(
    { size: 2, first: 8, last: 4, nodeRefs: [2, 1] },
    { size: 1, first: 8, last: 4, nodeRefs: [2, 1] },
  );
  trace.steps[2].snapshot = { ...trace.steps[2].snapshot, topologyRef: 1 };
  trace.steps[3].snapshot = { ...trace.steps[3].snapshot, topologyRef: 2 };
  const decoded = decodeTrace(response);
  expect(decoded.trace.steps[2].snapshot).toMatchObject({
    size: 2,
    nodes: [
      { id: 8, next: null },
      { id: 4, prev: 8 },
    ],
  });
  expect(decoded.trace.steps[3].snapshot.size).toBe(1);
  expect(decodeTrace(decoded)).toEqual(decoded);
  trace.steps[2].snapshot.phase = "COMMITTED";
  expect(() => decodeTrace(response)).toThrow();
});

it("keeps existing coordinates during insertion and renders removed and new links independently", () => {
  const response = wire();
  const { trace, topologyPool, nodePool } = response;
  nodePool.push(
    { id: 10, prev: 8, next: 4, element: { type: "INTEGER", value: "9" } },
    { ...nodePool[1], prev: 10 },
    { ...nodePool[0], next: 10 },
  );
  topologyPool.push(
    { size: 2, first: 8, last: 4, nodeRefs: [0, 1, 2] },
    { size: 2, first: 8, last: 4, nodeRefs: [0, 3, 2] },
    { size: 3, first: 8, last: 4, nodeRefs: [4, 2, 3] },
  );
  trace.steps[1] = {
    ...trace.steps[1],
    event: "LINKED_NODE_CREATED",
    details: { nodeId: 10, next: 4 },
    snapshot: { ...trace.steps[1].snapshot, topologyRef: 1 },
  };
  trace.steps[2] = {
    ...trace.steps[2],
    event: "LINKED_REFERENCE_WRITTEN",
    details: { nodeId: 4, field: "prev", previousTargetId: 8, targetId: 10 },
    snapshot: { ...trace.steps[2].snapshot, topologyRef: 2 },
  };
  trace.steps[4].snapshot = { ...trace.steps[4].snapshot, topologyRef: 3 };
  trace.committed = trace.steps[4].snapshot;
  const decoded = decodeTrace(response).trace;
  const operations = traceOperations(decoded)!;
  const before = decoded.before;
  const working = decoded.steps[2].snapshot;
  const end = decoded.committed;
  if (!isLinked(before) || !isLinked(working) || !isLinked(end))
    throw new Error("expected LinkedList");
  const original = positionsFor(before).positions;
  const during = positionsFor(working, operations[2]).positions;
  const after = positionsFor(end, operations[4]).positions;
  expect(during.get(8)).toEqual(original.get(8));
  expect(during.get(10)).toEqual(original.get(4));
  expect(during.get(4)!.x).toBeGreaterThan(original.get(4)!.x);
  expect(after).toEqual(during);
  expect(
    linksFor(working, decoded.steps[2]).filter(
      (link) => link.tone !== "normal",
    ),
  ).toEqual([
    { field: "prev", owner: 4, target: 8, tone: "removed" },
    { field: "prev", owner: 4, target: 10, tone: "added" },
  ]);
});
