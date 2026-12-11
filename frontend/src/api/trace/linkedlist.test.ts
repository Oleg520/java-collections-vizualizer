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

it("keeps the allocation slot stable as compact frames initialize the new node", () => {
  const response = wire();
  const { trace, topologyPool, nodePool } = response;
  const empty: LinkedNode = {
    id: 10,
    prev: null,
    next: null,
    element: { type: "NULL", value: null },
  };
  const valued: LinkedNode = {
    ...empty,
    element: { type: "INTEGER", value: "9" },
  };
  const forward = { ...valued, next: 4 };
  const linked = { ...forward, prev: 8 };
  nodePool.push(
    empty,
    valued,
    forward,
    linked,
    { ...nodePool[1], prev: 10 },
    { ...nodePool[0], next: 10 },
  );
  for (const nodeRefs of [
    [0, 1, 2],
    [0, 1, 3],
    [0, 1, 4],
    [0, 1, 5],
    [0, 6, 5],
    [7, 6, 5],
  ])
    topologyPool.push({ size: 2, first: 8, last: 4, nodeRefs });
  topologyPool.push({ size: 3, first: 8, last: 4, nodeRefs: [7, 5, 6] });
  const operation = {
    type: "ADD_AT",
    index: 1,
    element: valued.element,
    key: null,
    value: null,
  } as const;
  const start = trace.steps[0];
  const frames = [
    { event: "OPERATION_STARTED", details: {}, stage: "operation" },
    {
      event: "LINKED_NODE_CREATED",
      details: { nodeId: 10, successorId: 4 },
      stage: "constructor",
    },
    {
      event: "LINKED_ITEM_WRITTEN",
      details: {
        nodeId: 10,
        previousElement: empty.element,
        element: valued.element,
      },
      stage: "constructor",
    },
    {
      event: "LINKED_REFERENCE_WRITTEN",
      details: {
        nodeId: 10,
        field: "next",
        previousTargetId: null,
        targetId: 4,
      },
      stage: "constructor",
    },
    {
      event: "LINKED_REFERENCE_WRITTEN",
      details: {
        nodeId: 10,
        field: "prev",
        previousTargetId: null,
        targetId: 8,
      },
      stage: "constructor",
    },
    {
      event: "LINKED_REFERENCE_WRITTEN",
      details: { nodeId: 4, field: "prev", previousTargetId: 8, targetId: 10 },
      stage: "mutation",
    },
    {
      event: "LINKED_REFERENCE_WRITTEN",
      details: { nodeId: 8, field: "next", previousTargetId: 4, targetId: 10 },
      stage: "mutation",
    },
    {
      event: "LINKED_SIZE_WRITTEN",
      details: { previousSize: 2, size: 3 },
      stage: "mutation",
    },
    { event: "OPERATION_COMPLETED", details: {}, stage: "operation" },
  ];
  trace.operation = operation;
  trace.steps = frames.map(({ event, details, stage }, index) => ({
    ...start,
    operation,
    event,
    details,
    stage,
    index,
    snapshot: {
      ...start.snapshot,
      phase: index === 8 ? "COMMITTED" : "WORKING",
      topologyRef: Math.min(index, 7),
    },
  }));
  trace.committed = trace.steps[8].snapshot;
  const decoded = decodeTrace(response).trace;
  const operations = traceOperations(decoded)!;
  const before = decoded.before;
  const end = decoded.committed;
  if (!isLinked(before) || !isLinked(end))
    throw new Error("expected LinkedList");
  const original = positionsFor(before).positions;
  const after = positionsFor(end).positions;
  expect(after.get(10)).toEqual(original.get(4));
  expect(after.get(4)!.x).toBeGreaterThan(original.get(4)!.x);
  for (const [offset, expected] of [empty, valued, forward, linked].entries()) {
    const index = offset + 1;
    const frame = decoded.steps[index].snapshot;
    if (!isLinked(frame)) throw new Error("expected LinkedList");
    expect(frame.nodes.find((n) => n.id === 10)).toBe(expected);
    expect(positionsFor(frame, operations[index]).positions).toEqual(after);
  }
  const rewrite = decoded.steps[5];
  if (!isLinked(rewrite.snapshot)) throw new Error("expected LinkedList");
  expect(
    linksFor(rewrite.snapshot, rewrite).filter(
      (link) => link.tone !== "normal",
    ),
  ).toEqual([
    { field: "prev", owner: 4, target: 8, tone: "removed" },
    { field: "prev", owner: 4, target: 10, tone: "added" },
  ]);
});
