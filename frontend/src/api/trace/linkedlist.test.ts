import { expect, it } from "vitest";
import { decodeTrace, type CompactLinkedTrace } from "./decodeTrace";
import { isLinked } from "../types";

const input = (): CompactLinkedTrace => ({
  schemaVersion: 3,
  sessionId: "linked",
  revision: 4,
  encoding: "linked-nodes-v1",
  nodePool: [
    { id: 1, element: { type: "NULL", value: null }, prevId: null, nextId: 2 },
    {
      id: 2,
      element: { type: "INTEGER", value: "21" },
      prevId: 1,
      nextId: null,
    },
  ],
  framePool: [
    {
      collection: "LINKED_LIST",
      phase: "COMMITTED",
      size: 2,
      capacity: 128,
      firstId: 1,
      lastId: 2,
      nodes: [0, 1],
    },
    {
      collection: "LINKED_LIST",
      phase: "WORKING",
      size: 2,
      capacity: 128,
      firstId: 1,
      lastId: 2,
      nodes: [0, 1],
    },
  ],
  trace: {
    schemaVersion: 3,
    collection: "LINKED_LIST",
    operation: { type: "GET_AT", key: null, value: null, index: 1 },
    result: {
      found: true,
      previousValue: null,
      value: null,
      kind: "ELEMENT",
      element: { type: "INTEGER", value: "21" },
    },
    before: 0,
    committed: 0,
    steps: [
      {
        index: 0,
        operation: { type: "GET_AT", key: null, value: null, index: 1 },
        event: "LINK_TRAVERSED",
        stage: "traversal",
        message: "prev",
        details: { direction: "prev" },
        snapshot: 1,
      },
    ],
  },
});

it("decodes compact node and frame references while reusing equal snapshots", () => {
  const source = input();
  const decoded = decodeTrace(source).trace;
  expect(isLinked(decoded.before)).toBe(true);
  if (!isLinked(decoded.before))
    throw new Error("Expected LinkedList snapshot");
  const stepSnapshot = decoded.steps[0].snapshot;
  if (!isLinked(stepSnapshot))
    throw new Error("Expected LinkedList step snapshot");
  expect(
    decoded.before.nodes.map((node) => [node.id, node.prevId, node.nextId]),
  ).toEqual([
    [1, null, 2],
    [2, 1, null],
  ]);
  expect(decoded.before.nodes[0]).toBe(stepSnapshot.nodes[0]);
  expect(decoded.before).not.toBe(stepSnapshot);
});

it("rejects invalid compact frame and node references", () => {
  const badFrame = input();
  badFrame.trace.before = 10;
  expect(() => decodeTrace(badFrame)).toThrow("Повреждённая ссылка");
  const badNode = input();
  badNode.framePool[0].nodes[0] = 9;
  expect(() => decodeTrace(badNode)).toThrow("Повреждённая ссылка");
});
