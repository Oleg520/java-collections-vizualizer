import {
  isLinked,
  type LinkedSnapshot,
  type Step,
  type Trace,
} from "../../api/types";

export const card = { width: 116, height: 72 };
const stride = 174;
const left = 48;
const chainY = 92;
const pendingY = 220;
export const canvasHeight = pendingY + card.height + 20;

export type Position = { x: number; y: number };
export const endpoints = ["first", "last"] as const;
type Endpoint = (typeof endpoints)[number];
type LinkField = Endpoint | "prev" | "next";
export type Link = {
  field: LinkField;
  owner: number | null;
  target: number | null;
  tone: "normal" | "followed" | "added" | "removed";
};

type OperationLayout = {
  before?: LinkedSnapshot;
  created?: number;
  slot?: number;
};

export function traceOperations(trace?: Trace) {
  let before = trace?.before;
  let operation: OperationLayout = {};
  return trace?.steps.map((step) => {
    if (step.event === "OPERATION_STARTED")
      operation = { before: before && isLinked(before) ? before : undefined };
    if (step.event === "LINKED_NODE_CREATED") {
      const { nodeId, next } = step.details;
      const nodes = operation.before?.nodes ?? [];
      operation.created = typeof nodeId === "number" ? nodeId : undefined;
      operation.slot =
        next === null ? nodes.length : nodes.findIndex((n) => n.id === next);
    }
    if (step.snapshot.phase === "COMMITTED") before = step.snapshot;
    return operation;
  });
}

export function positionsFor(
  state: LinkedSnapshot,
  operation?: OperationLayout,
) {
  const working = state.phase === "WORKING";
  const baseline = (working && operation?.before?.nodes) || state.nodes;
  const slots = new Map(baseline.map((node, slot) => [node.id, slot]));
  const positions = new Map<number, Position>();
  let right = left + card.width + 2 * stride;
  for (const [index, node] of state.nodes.entries()) {
    const pending = working && node.id === operation?.created;
    const slot = pending
      ? (operation?.slot ?? index)
      : (slots.get(node.id) ?? index);
    const x = left + Math.max(0, slot) * stride;
    positions.set(node.id, { x, y: pending ? pendingY : chainY });
    right = Math.max(right, x + card.width + left);
  }
  return { positions, width: right };
}

const nodeId = (value: unknown) => (typeof value === "number" ? value : null);

export function linksFor(state: LinkedSnapshot, step?: Step): Link[] {
  const details = step?.details ?? {};
  const write = step?.event === "LINKED_REFERENCE_WRITTEN";
  const changedOwner = nodeId(details.nodeId);
  const links: Link[] = [];
  const add = (
    field: LinkField,
    owner: number | null,
    target: number | null,
  ) => {
    let tone: Link["tone"] = "normal";
    if (write && details.field === field && owner === changedOwner) {
      const previous = nodeId(details.previousTargetId);
      if (previous !== null || owner === null)
        links.push({ field, owner, target: previous, tone: "removed" });
      tone = "added";
    } else if (
      (step?.event === "LINKED_START" && details.endpoint === field) ||
      (step?.event === "LINKED_HOP" &&
        details.direction === field &&
        details.fromNodeId === owner) ||
      (step?.event === "LINKED_NODE_CREATED" &&
        details.nodeId === owner &&
        target !== null)
    ) {
      tone = step?.event === "LINKED_NODE_CREATED" ? "added" : "followed";
    }
    links.push({ field, owner, target, tone });
  };
  add("first", null, state.first);
  add("last", null, state.last);
  for (const { id, prev, next } of state.nodes) {
    add("prev", id, prev);
    add("next", id, next);
  }
  // Paint active references above neutral links and keep null labels legible
  // where another route crosses their position.
  return [
    ...links.filter((link) => link.target !== null && link.tone === "normal"),
    ...links.filter((link) => link.target !== null && link.tone !== "normal"),
    ...links.filter((link) => link.target === null),
  ];
}

export function nodePlacements(
  state: LinkedSnapshot,
  operation?: OperationLayout,
) {
  const reachable = new Set<number>();
  const byId = new Map(state.nodes.map((node) => [node.id, node]));
  for (const [head, field] of [
    [state.first, "next"],
    [state.last, "prev"],
  ] as const) {
    const seen = new Set<number>();
    let id = head;
    while (id !== null && !seen.has(id)) {
      const node = byId.get(id);
      if (!node) break;
      seen.add(id);
      reachable.add(id);
      id = node[field];
    }
  }
  return new Map(
    state.nodes.map(({ id }) => [
      id,
      state.phase === "WORKING" && id === operation?.created
        ? "staged"
        : reachable.has(id)
          ? "connected"
          : "detached",
    ]),
  );
}

export function endpointTargets(links: Link[]) {
  // For a write to null, keep the label at the old target for the comparison frame.
  const source = (field: Endpoint) =>
    links.find((link) => link.field === field && link.tone !== "removed")
      ?.target ??
    links.find((link) => link.field === field && link.tone === "removed")
      ?.target ??
    null;
  return { first: source("first"), last: source("last") };
}

type EndpointTargets = ReturnType<typeof endpointTargets>;

export function pointerPosition(
  field: Endpoint,
  positions: Map<number, Position>,
  targets: EndpointTargets,
): Position {
  const anchor = positions.get(targets[field] ?? -1);
  return {
    x: (anchor?.x ?? left) + (field === "first" ? 27 : 89),
    y: field === "first" ? 16 : 46,
  };
}

function roundedPath(points: Position[]) {
  const [start, ...ends] = points.filter(
    (point, i) =>
      i === 0 || point.x !== points[i - 1].x || point.y !== points[i - 1].y,
  );
  let path = `M ${start.x} ${start.y}`;
  let previous = start;
  for (const [i, corner] of ends.entries()) {
    const next = ends[i + 1];
    if (!next) return `${path} L ${corner.x} ${corner.y}`;
    const inLength =
      Math.abs(previous.x - corner.x) + Math.abs(previous.y - corner.y);
    const outLength = Math.abs(next.x - corner.x) + Math.abs(next.y - corner.y);
    if ((previous.x === corner.x) === (next.x === corner.x)) {
      path += ` L ${corner.x} ${corner.y}`;
    } else {
      const radius = Math.min(7, inLength / 2, outLength / 2);
      const inset = (point: Position) =>
        `${corner.x + Math.sign(point.x - corner.x) * radius} ${corner.y + Math.sign(point.y - corner.y) * radius}`;
      path += ` L ${inset(previous)} Q ${corner.x} ${corner.y} ${inset(next)}`;
    }
    previous = corner;
  }
  return path;
}

type Route = { d: string; terminal?: Position };

export function referenceRoute(
  link: Link,
  positions: Map<number, Position>,
  targets: EndpointTargets,
): Route | undefined {
  const target = positions.get(link.target ?? -1);
  const old = link.tone === "removed";
  if (link.field === "first" || link.field === "last") {
    const first = link.field === "first";
    const side = first ? -1 : 1;
    const label = pointerPosition(link.field, positions, targets);
    const start = {
      x: label.x + (old ? -7 : link.tone === "added" ? 7 : 0) * side,
      y: label.y + 9,
    };
    const rail = label.y + (old ? 14 : 20);
    if (!target) {
      const offset = old || link.tone === "added" ? 25 * side : 0;
      const terminal = { x: label.x + offset, y: rail + 14 };
      return {
        d: roundedPath([
          start,
          { x: start.x, y: rail },
          { x: terminal.x, y: rail },
          { x: terminal.x, y: terminal.y - 7 },
        ]),
        terminal,
      };
    }
    const port = target.x + (first ? 27 : 89);
    const approach = target.y - 17;
    // A reference to a staged node goes around the main row.
    const corridor =
      target.y > chainY + card.height + 8
        ? target.x + (first ? -42 : card.width + 42)
        : port;
    return {
      d: roundedPath([
        start,
        { x: start.x, y: rail },
        { x: corridor, y: rail },
        { x: corridor, y: approach },
        { x: port, y: approach },
        { x: port, y: target.y - 4 },
      ]),
    };
  }

  const owner = positions.get(link.owner ?? -1);
  if (!owner) return;
  const next = link.field === "next";
  const direction = next ? 1 : -1;
  const yOffset = next ? 24 : 49;
  const start = { x: owner.x + (next ? card.width : 0), y: owner.y + yOffset };
  if (!target) {
    const terminal = { x: start.x + direction * 24, y: start.y };
    return {
      d: roundedPath([
        start,
        { x: terminal.x - direction * 14, y: terminal.y },
      ]),
      terminal,
    };
  }
  const end = {
    x: target.x + (next ? -4 : card.width + 4),
    y: target.y + yOffset,
  };
  const horizontal = (target.x - owner.x) * direction;
  if (horizontal >= card.width + 20 && horizontal <= stride + 0.01) {
    if (start.y === end.y) return { d: roundedPath([start, end]) };
    // Offset the vertical legs within the same gap in opposite directions.
    const turn = start.x + (end.x - start.x) / 3;
    return {
      d: roundedPath([
        start,
        { x: turn, y: start.y },
        { x: turn, y: end.y },
        end,
      ]),
    };
  }
  const upper = Math.min(owner.y, target.y);
  const lower = Math.max(owner.y, target.y);
  const betweenRows = lower - upper >= card.height + 32;
  // Across rows, reserve one lane for next near the upper row and one for prev
  // near the lower row. Offsetting their vertical legs also separates reciprocal
  // references that meet cards in the same column.
  const lane = betweenRows
    ? next
      ? upper + card.height + 13
      : lower - 13
    : next
      ? upper - 14
      : lower + card.height + 14;
  const offset = next ? 16 : 9;
  const out = start.x + direction * offset;
  const into = end.x - direction * (offset - 4);
  return {
    d: roundedPath([
      start,
      { x: out, y: start.y },
      { x: out, y: lane },
      { x: into, y: lane },
      { x: into, y: end.y },
      end,
    ]),
  };
}
