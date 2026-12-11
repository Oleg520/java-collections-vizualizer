import { describe, expect, it } from "vitest";
import type { LinkedNode, LinkedSnapshot, Step, Trace } from "../../api/types";
import {
  allocationOpacity,
  card,
  endpointTargets,
  linksFor,
  nodePlacements,
  nullMarker,
  pointerPosition,
  positionsFor,
  referenceRoute,
  rowY,
  traceOperations,
  type Link,
} from "./layout";

const element = { type: "STRING", value: "A" } as const;
const a: LinkedNode = { id: 1, prev: null, next: 2, element };
const b: LinkedNode = { id: 2, prev: 1, next: null, element };
const x: LinkedNode = { id: 3, prev: 1, next: 2, element };
const uninitialized: LinkedNode = {
  id: 3,
  prev: null,
  next: null,
  element: { type: "NULL", value: null },
};

function snapshot(
  nodes: LinkedNode[],
  phase: LinkedSnapshot["phase"] = "WORKING",
  first: number | null = nodes[0]?.id ?? null,
  last: number | null = nodes.at(-1)?.id ?? null,
): LinkedSnapshot {
  return {
    collection: "LINKED_LIST",
    phase,
    size: nodes.length,
    first,
    last,
    nodes,
  };
}

const operation = { type: "ADD_AT", index: 1, key: null, value: null } as const;
function step(
  frame: LinkedSnapshot,
  event: string,
  details: Step["details"] = {},
): Step<LinkedSnapshot> {
  return {
    index: 0,
    operation,
    event,
    details,
    message: "",
    stage: "",
    snapshot: frame,
  };
}

const coordinates = (d: string) => d.match(/-?\d+(?:\.\d+)?/g)!.map(Number);

function drawnLinks(
  frame: Step<LinkedSnapshot>,
  positions: ReturnType<typeof positionsFor>["positions"],
) {
  const links = linksFor(frame.snapshot, frame);
  const pointers = endpointTargets(links);
  return (field: Link["field"], owner: number, target: number) => {
    const link = links.find(
      (link) =>
        link.field === field && link.owner === owner && link.target === target,
    );
    return (
      link && {
        tone: link.tone,
        d: referenceRoute(link, positions, pointers)!.d,
      }
    );
  };
}

function expectBypass(link: { d: string }, field: "next" | "prev") {
  expect(link.d.match(/[A-Z]/g)).toEqual(["M", "C"]);
  const [, startY, , cp1Y, , cp2Y, , endY] = coordinates(link.d);
  const edge = field === "next" ? rowY : rowY + card.height;
  expect(startY).toBe(edge);
  for (const point of [cp1Y, cp2Y, endY]) {
    expect(field === "next" ? point < edge : point > edge).toBe(true);
  }
}

describe("LinkedList physical layout", () => {
  it.each([
    { successor: 1, order: [3, 1, 2] },
    { successor: 2, order: [1, 3, 2] },
    { successor: null, order: [1, 2, 3] },
  ])(
    "opens a slot before $successor from allocation until commit and on rewind",
    ({ successor, order }) => {
      const before = snapshot([a, b], "COMMITTED");
      const allocated = snapshot([a, b, uninitialized], "WORKING", 1, 2);
      const settled = snapshot(
        order.map((id) => allocated.nodes.find((n) => n.id === id)!),
        "COMMITTED",
      );
      const frames = [
        step({ ...before, phase: "WORKING" }, "OPERATION_STARTED"),
        step(allocated, "LINKED_NODE_CREATED", {
          nodeId: 3,
          successorId: successor,
        }),
        step(allocated, "LINKED_REFERENCE_WRITTEN"),
        step(settled, "OPERATION_COMPLETED"),
      ];
      const operations = traceOperations({ before, steps: frames } as Trace)!;
      const at = (index: number) =>
        positionsFor(frames[index].snapshot, operations[index]);
      expect(at(0).nodes.map((n) => n.id)).toEqual([1, 2]);
      for (const index of [1, 2, 3, 2, 1]) {
        const layout = at(index);
        expect(layout.nodes.map((n) => n.id)).toEqual(order);
        expect(layout.positions).toEqual(at(1).positions);
        expect([
          ...layout.nodes.map((n) => layout.positions.get(n.id)!.slot),
        ]).toEqual([0, 1, 2]);
      }
      expect(at(0).positions).toEqual(positionsFor(before).positions);
    },
  );

  it("reveals the allocated node only when its marker fits, or immediately starts fading at the tail", () => {
    const { positions } = positionsFor(snapshot([a, b]));
    const spacing = positions.get(b.id)!.x - positions.get(a.id)!.x;
    const clearance = card.width + nullMarker.offset + nullMarker.width / 2;
    expect(allocationOpacity(0, spacing)).toBe(0);
    expect(allocationOpacity(clearance / spacing - 0.01, spacing)).toBe(0);
    expect(
      allocationOpacity((clearance + spacing) / (2 * spacing), spacing),
    ).toBeCloseTo(0.5);
    expect(allocationOpacity(1, spacing)).toBe(1);
    expect(allocationOpacity(0.35)).toBe(0.35);
  });

  it("opens a bypass continuously from the previous straight link", () => {
    const previous = positionsFor(snapshot([a, b])).positions;
    const next = positionsFor(snapshot([a, x, b])).positions;
    const atStart = new Map(
      [...next].map(([id, point]) => [
        id,
        { ...point, x: previous.get(id)?.x ?? point.x },
      ]),
    );
    const pointers = { first: 1, last: 2 };
    for (const [field, owner, target] of [
      ["next", 1, 2],
      ["prev", 2, 1],
    ] as const) {
      const link = { field, owner, target, tone: "normal" } as const;
      expect(referenceRoute(link, atStart, pointers, 0)).toEqual(
        referenceRoute(link, previous, pointers),
      );
      const opening = referenceRoute(link, next, pointers, 0.5)!;
      const settled = referenceRoute(link, next, pointers, 1)!;
      expect(opening.d).toContain("C");
      expect(opening.d).not.toBe(settled.d);
      expectBypass(settled, field);
    }
  });

  it("makes both physical bypasses visible before, during and after a middle insert", () => {
    const before = snapshot([a, b], "COMMITTED");
    const allocated = snapshot([a, b, uninitialized], "WORKING", 1, 2);
    const itemWritten = {
      ...allocated,
      nodes: [a, b, { ...uninitialized, element }],
    };
    const nextWritten = { ...allocated, nodes: [a, b, { ...x, prev: null }] };
    const prevWritten = { ...allocated, nodes: [a, b, x] };
    const rewrotePrev = { ...allocated, nodes: [a, { ...b, prev: 3 }, x] };
    const rewroteNext = {
      ...rewrotePrev,
      nodes: [{ ...a, next: 3 }, rewrotePrev.nodes[1], x],
    };
    const committed = snapshot(
      [rewroteNext.nodes[0], x, rewrotePrev.nodes[1]],
      "COMMITTED",
    );
    const steps = [
      step({ ...before, phase: "WORKING" }, "OPERATION_STARTED"),
      step(allocated, "LINKED_NODE_CREATED", { nodeId: 3, successorId: 2 }),
      step(itemWritten, "LINKED_ITEM_WRITTEN", { nodeId: 3 }),
      step(nextWritten, "LINKED_REFERENCE_WRITTEN", {
        nodeId: 3,
        field: "next",
        previousTargetId: null,
        targetId: 2,
      }),
      step(prevWritten, "LINKED_REFERENCE_WRITTEN", {
        nodeId: 3,
        field: "prev",
        previousTargetId: null,
        targetId: 1,
      }),
      step(rewrotePrev, "LINKED_REFERENCE_WRITTEN", {
        nodeId: 2,
        field: "prev",
        previousTargetId: 1,
        targetId: 3,
      }),
      step(rewroteNext, "LINKED_REFERENCE_WRITTEN", {
        nodeId: 1,
        field: "next",
        previousTargetId: 2,
        targetId: 3,
      }),
      step(committed, "OPERATION_COMPLETED"),
    ];
    const operations = traceOperations({ before, steps } as Trace)!;
    const at = (i: number) =>
      drawnLinks(
        steps[i],
        positionsFor(steps[i].snapshot, operations[i]).positions,
      );
    expect(at(0)("next", 1, 2)?.d).toContain("H");
    expectBypass(at(1)("next", 1, 2)!, "next");
    expectBypass(at(1)("prev", 2, 1)!, "prev");
    for (const index of [1, 2]) {
      expect(at(index)("next", 3, 2)).toBeUndefined();
      expect(at(index)("prev", 3, 1)).toBeUndefined();
      expect(linksFor(steps[index].snapshot, steps[index])).toEqual(
        expect.arrayContaining([
          { field: "next", owner: 3, target: null, tone: "normal" },
          { field: "prev", owner: 3, target: null, tone: "normal" },
        ]),
      );
    }
    expect(at(3)("next", 3, 2)).toMatchObject({
      tone: "added",
      d: expect.stringContaining("H"),
    });
    expect(at(3)("prev", 3, 1)).toBeUndefined();
    expect(at(4)("next", 3, 2)?.tone).toBe("normal");
    expect(at(4)("prev", 3, 1)).toMatchObject({
      tone: "added",
      d: expect.stringContaining("H"),
    });
    expect(at(5)("prev", 2, 1)?.tone).toBe("removed");
    expectBypass(at(5)("prev", 2, 1)!, "prev");
    expect(at(5)("prev", 2, 3)).toMatchObject({
      tone: "added",
      d: expect.stringContaining("H"),
    });
    expect(at(6)("next", 1, 2)?.tone).toBe("removed");
    expectBypass(at(6)("next", 1, 2)!, "next");
    expect(at(6)("next", 1, 3)).toMatchObject({
      tone: "added",
      d: expect.stringContaining("H"),
    });
    expect(at(7)("next", 1, 2)).toBeUndefined();
    expect(at(7)("prev", 2, 3)?.d).toContain("H");
    expect(at(1)("next", 1, 2)?.d).toBe(at(6)("next", 1, 2)?.d);
  });

  it("keeps a removed node in its slot until commit and then closes the gap", () => {
    const before = snapshot(
      [a, { ...b, next: 3 }, { ...x, prev: 2, next: null }],
      "COMMITTED",
    );
    const working = snapshot(
      [
        { ...a, next: 3 },
        { ...b, prev: null, next: null },
        { ...x, prev: 1, next: null },
      ],
      "WORKING",
      1,
      3,
    );
    const settled = snapshot([working.nodes[0], working.nodes[2]], "COMMITTED");
    const start = step({ ...before, phase: "WORKING" }, "OPERATION_STARTED");
    const rewrite = step(working, "LINKED_REFERENCE_WRITTEN", {
      nodeId: 3,
      field: "prev",
      previousTargetId: 2,
      targetId: 1,
    });
    const frames = [start, rewrite, step(settled, "OPERATION_COMPLETED")];
    const operations = traceOperations({ before, steps: frames } as Trace)!;
    const at = (i: number) => positionsFor(frames[i].snapshot, operations[i]);
    expect(at(1).positions).toEqual(at(0).positions);
    expect(nodePlacements(working, operations[1]).get(2)).toBe("detached");
    const links = drawnLinks(rewrite, at(1).positions);
    expectBypass(links("next", 1, 3)!, "next");
    expectBypass(links("prev", 3, 1)!, "prev");
    expect(links("prev", 3, 2)).toMatchObject({
      tone: "removed",
      d: expect.stringContaining("H"),
    });
    expect(at(2).positions.get(3)).toEqual(at(0).positions.get(2));
    expect(at(2).positions.has(2)).toBe(false);
    expect(at(1).positions.get(2)).toEqual(at(0).positions.get(2));
  });

  it("closes the scroll extent when a sought clear frame is empty", () => {
    const chain = Array.from({ length: 10 }, (_, i) => ({
      id: i + 1,
      element,
      prev: i > 0 ? i : null,
      next: i < 9 ? i + 2 : null,
    }));
    const before = snapshot(chain, "COMMITTED");
    const stillVisible = snapshot(
      chain.map((node) => ({ ...node, prev: null, next: null })),
      "WORKING",
      null,
      null,
    );
    const settled = snapshot([], "COMMITTED");
    const frames = [
      step({ ...before, phase: "WORKING" }, "OPERATION_STARTED"),
      step(stillVisible, "LINKED_SIZE_WRITTEN"),
      step(settled, "OPERATION_COMPLETED"),
    ];
    const operations = traceOperations({ before, steps: frames } as Trace)!;
    expect(positionsFor(stillVisible, operations[1]).width).toBe(
      positionsFor(before).width,
    );
    expect(positionsFor(settled, operations[2]).width).toBe(
      positionsFor(settled).width,
    );
  });

  it("shows a colored null terminal and one position per endpoint during a write", () => {
    const only = { ...a, next: null };
    const emptyFirst = snapshot([only], "WORKING", null, 1);
    const current = step(emptyFirst, "LINKED_REFERENCE_WRITTEN", {
      field: "first",
      nodeId: null,
      previousTargetId: 1,
      targetId: null,
    });
    const links = linksFor(emptyFirst, current);
    const { positions } = positionsFor(emptyFirst);
    const targets = endpointTargets(links);
    const old = links.find(
      (link) => link.field === "first" && link.tone === "removed",
    )!;
    const added = links.find(
      (link) => link.field === "first" && link.tone === "added",
    )!;
    expect(referenceRoute(old, positions, targets)?.terminal).toBeUndefined();
    const terminal = referenceRoute(added, positions, targets)?.terminal;
    expect(terminal).toBeDefined();
    expect(
      pointerPosition("first", positions, targets).x - terminal!.x,
    ).toBeGreaterThan(14);
    expect(targets).toEqual({ first: 1, last: 1 });
    const first = pointerPosition("first", positions, targets);
    const last = pointerPosition("last", positions, targets);
    expect(last.y).toBe(first.y);
    expect(last.x - first.x).toBeGreaterThan(40);
    for (const link of links.filter((link) => link.target === null))
      expect(referenceRoute(link, positions, targets)?.terminal).toBeDefined();
    const withDetached = snapshot([only, b], "WORKING", 1, 1);
    const clearedNext = step(withDetached, "LINKED_REFERENCE_WRITTEN", {
      field: "next",
      nodeId: 1,
      previousTargetId: 2,
      targetId: null,
    });
    expect(linksFor(withDetached, clearedNext)).toContainEqual({
      field: "next",
      owner: 1,
      target: null,
      tone: "added",
    });
    for (const field of ["prev", "next"] as const) {
      const hitNull = step(emptyFirst, "LINKED_HOP", {
        fromNodeId: 1,
        direction: field,
        nodeId: null,
      });
      expect(linksFor(emptyFirst, hitNull)).toContainEqual({
        field,
        owner: 1,
        target: null,
        tone: "followed",
      });
    }
  });

  it("distinguishes staged and detached nodes using only physical pointers", () => {
    const before = snapshot([a, b], "COMMITTED");
    const working = snapshot(
      [{ ...a, next: null, prev: null }, { ...b, prev: null }, uninitialized],
      "WORKING",
      1,
      2,
    );
    const allocation = step(working, "LINKED_NODE_CREATED", {
      nodeId: 3,
      successorId: 2,
    });
    const frames = [
      step({ ...before, phase: "WORKING" }, "OPERATION_STARTED"),
      allocation,
    ];
    const operations = traceOperations({ before, steps: frames } as Trace)!;
    expect([...nodePlacements(working, operations[1])]).toEqual([
      [1, "connected"],
      [2, "connected"],
      [3, "staged"],
    ]);
    const cut = { ...working, first: 2 };
    expect([...nodePlacements(cut, operations[1])]).toEqual([
      [1, "detached"],
      [2, "connected"],
      [3, "staged"],
    ]);
    expect(
      nodePlacements({ ...cut, last: null, first: null }, operations[1]).get(2),
    ).toBe("detached");
    expect(nodePlacements(before).get(1)).toBe("connected");
  });
});
