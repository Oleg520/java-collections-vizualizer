import { describe, expect, it } from "vitest";
import type { LinkedNode, LinkedSnapshot, Step, Trace } from "../../api/types";
import {
  endpointTargets,
  linksFor,
  nodePlacements,
  pointerPosition,
  positionsFor,
  referenceRoute,
  traceOperations,
  type Link,
} from "./layout";

const element = { type: "STRING", value: "A" } as const;
const a: LinkedNode = { id: 1, prev: null, next: 2, element };
const b: LinkedNode = { id: 2, prev: 1, next: null, element };
const x: LinkedNode = { id: 3, prev: 1, next: 2, element };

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

function routePositions(d: string) {
  return [
    ...d.matchAll(/([MLQ]) (-?[\d.]+) (-?[\d.]+)(?: (-?[\d.]+) (-?[\d.]+))?/g),
  ].map(([, command, x1, y1, x2, y2]) => ({
    command,
    x: Number(x2 ?? x1),
    y: Number(y2 ?? y1),
  }));
}

function straightSegments(d: string) {
  const commands = routePositions(d);
  return commands.flatMap(({ command, x, y }, i) =>
    command === "L"
      ? [
          {
            x0: commands[i - 1].x,
            y0: commands[i - 1].y,
            x1: x,
            y1: y,
          },
        ]
      : [],
  );
}

function routesOverlap(first: string, second: string) {
  const overlap = (a: number, b: number, c: number, d: number) =>
    Math.min(Math.max(a, b), Math.max(c, d)) >
    Math.max(Math.min(a, b), Math.min(c, d));
  return straightSegments(first).some((a) =>
    straightSegments(second).some(
      (b) =>
        (a.y0 === a.y1 &&
          a.y0 === b.y0 &&
          b.y0 === b.y1 &&
          overlap(a.x0, a.x1, b.x0, b.x1)) ||
        (a.x0 === a.x1 &&
          a.x0 === b.x0 &&
          b.x0 === b.x1 &&
          overlap(a.y0, a.y1, b.y0, b.y1)),
    ),
  );
}

describe("LinkedList physical layout", () => {
  it("uses separate rounded lanes at allocation, each rewrite, and rewind", () => {
    const before = snapshot([a, b], "COMMITTED");
    const allocated = snapshot([a, b, x], "WORKING", 1, 2);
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
      step(allocated, "LINKED_NODE_CREATED", { nodeId: 3, next: 2 }),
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
    const trace: Trace<LinkedSnapshot> = {
      collection: "LINKED_LIST",
      schemaVersion: 1,
      operation,
      before,
      committed,
      steps,
      result: { found: false, value: null, previousValue: null },
    };
    const operations = traceOperations(trace)!;
    const get = (index: number) => {
      const current = steps[index];
      const { positions } = positionsFor(current.snapshot, operations[index]);
      const links = linksFor(current.snapshot, current);
      const targets = endpointTargets(links);
      const d = (field: Link["field"], owner: number, target: number) => {
        const link = links.find(
          (link) =>
            link.field === field &&
            link.owner === owner &&
            link.target === target,
        );
        return link && referenceRoute(link, positions, targets)?.d;
      };
      return { positions, d };
    };
    const created = get(1);
    expect(created.d("next", 3, 2)).toContain("Q");
    expect(created.d("prev", 3, 1)).toContain("Q");
    expect(created.d("next", 1, 2)).not.toContain("Q");
    for (const index of [2, 3]) {
      const current = get(index);
      expect(current.positions).toEqual(created.positions);
      const next = current.d("next", 3, 2)!;
      const prev = current.d("prev", 2, 3)!;
      expect(next).toContain("Q");
      expect(prev).toContain("Q");
      expect(routesOverlap(next, prev)).toBe(false);
    }
    const lastWorking = get(3);
    const settled = get(4);
    expect(settled.positions.get(3)).toEqual(created.positions.get(2));
    expect(get(3).d("prev", 2, 3)).toBe(lastWorking.d("prev", 2, 3));
    expect(get(1).positions).toEqual(created.positions);
    expect(get(1).d("prev", 2, 3)).toBeUndefined();

    const links = linksFor(rewroteNext, steps[3]);
    const targets = endpointTargets(links);
    const pair = links.filter(
      ({ owner, target }) =>
        (owner === 2 && target === 3) || (owner === 3 && target === 2),
    );
    // Intermediate positions while opening the slot and then lifting the staged node.
    for (const fraction of [0, 0.1, 0.28, 0.4, 0.5, 0.65, 0.85, 1]) {
      const positions = new Map(lastWorking.positions);
      for (const id of [2, 3]) {
        const old = lastWorking.positions.get(id)!;
        const end = settled.positions.get(id)!;
        positions.set(id, {
          x: old.x + (end.x - old.x) * Math.min(fraction * 2, 1),
          y: old.y + (end.y - old.y) * Math.max(fraction * 2 - 1, 0),
        });
      }
      const [next, prev] = pair.map(
        (link) => referenceRoute(link, positions, targets)!.d,
      );
      expect(routesOverlap(next, prev), `fraction ${fraction}`).toBe(false);
    }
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
    expect(
      pointerPosition("last", positions, targets).y -
        pointerPosition("first", positions, targets).y,
    ).toBeGreaterThan(18);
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
      [{ ...a, next: null, prev: null }, { ...b, prev: null }, x],
      "WORKING",
      1,
      2,
    );
    const allocation = step(working, "LINKED_NODE_CREATED", {
      nodeId: 3,
      next: 2,
    });
    const operations = traceOperations({
      before,
      steps: [allocation],
    } as Trace)!;
    expect([...nodePlacements(working, operations[0])]).toEqual([
      [1, "connected"],
      [2, "connected"],
      [3, "staged"],
    ]);
    const cut = { ...working, first: 2 };
    expect([...nodePlacements(cut, operations[0])]).toEqual([
      [1, "detached"],
      [2, "connected"],
      [3, "staged"],
    ]);
    expect(nodePlacements({ ...cut, last: null, first: null }).get(2)).toBe(
      "detached",
    );
    expect(nodePlacements(before).get(1)).toBe("connected");
  });
});
