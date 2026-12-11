import {
  isLinked,
  type LinkedSnapshot,
  type Step,
  type Trace,
} from "../../api/types";

export const card = { width: 116, height: 72 };
export const nullMarker = { width: 28, height: 14, offset: 24 };
const stride = 174;
const left = 48;
export const rowY = 104;
const curveHeight = 52;
export const canvasHeight = rowY + card.height + curveHeight + 10;

type Point = { x: number; y: number };
export type NodePosition = { x: number; slot: number };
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
  insertion?: { id: number; slot: number };
};

export function traceOperations(trace?: Trace) {
  let before = trace?.before;
  let operation: OperationLayout = {};
  return trace?.steps.map((step) => {
    if (step.event === "OPERATION_STARTED")
      operation = { before: before && isLinked(before) ? before : undefined };
    if (step.event === "LINKED_NODE_CREATED") {
      const { nodeId, successorId, next } = step.details;
      const successor = successorId === undefined ? next : successorId;
      const nodes = operation.before?.nodes ?? [];
      const slot =
        successor === null
          ? nodes.length
          : nodes.findIndex((n) => n.id === successor);
      if (typeof nodeId === "number" && slot >= 0)
        operation = { ...operation, insertion: { id: nodeId, slot } };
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
  const insertion = working ? operation?.insertion : undefined;
  const slots = new Map(baseline.map((node, slot) => [node.id, slot]));
  const positions = new Map<number, NodePosition>();
  for (const [index, node] of state.nodes.entries()) {
    let slot = slots.get(node.id) ?? index;
    if (insertion) {
      if (node.id === insertion.id) slot = insertion.slot;
      else if (slot >= insertion.slot) slot++;
    }
    positions.set(node.id, { slot, x: left + slot * stride });
  }
  const nodes = [...state.nodes].sort(
    (a, b) => positions.get(a.id)!.slot - positions.get(b.id)!.slot,
  );
  // The closing animation needs space for the former slot. Empty states
  // collapse the scroll extent so their endpoint labels stay in view.
  const closingSlot =
    state.phase === "COMMITTED" &&
    nodes.length > 0 &&
    operation?.before?.nodes.length === nodes.length + 1;
  const length = Math.max(1, nodes.length + (closingSlot ? 1 : 0));
  return {
    positions,
    nodes,
    width: 2 * left + card.width + (length - 1) * stride,
  };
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
        details.fromNodeId === owner)
    ) {
      tone = "followed";
    }
    links.push({ field, owner, target, tone });
  };
  add("first", null, state.first);
  add("last", null, state.last);
  for (const { id, prev, next } of state.nodes) {
    add("prev", id, prev);
    add("next", id, next);
  }
  // Keep the current write or read legible above neutral references.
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
      state.phase === "WORKING" && id === operation?.insertion?.id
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

const pointerPort = (field: Endpoint) => (field === "first" ? 27 : 89);

export function pointerPosition(
  field: Endpoint,
  positions: Map<number, NodePosition>,
  targets: EndpointTargets,
): Point {
  const anchor = positions.get(targets[field] ?? -1);
  return { x: (anchor?.x ?? left) + pointerPort(field), y: 19 };
}

type Route = { d: string; terminal?: Point };

const interpolate = (from: number, to: number, fraction: number) =>
  from + (to - from) * fraction;

export function allocationOpacity(opening: number, slotWidth?: number) {
  if (slotWidth === undefined) return opening;
  const clearance = card.width + nullMarker.offset + nullMarker.width / 2;
  return Math.max(
    0,
    (opening * slotWidth - clearance) / (slotWidth - clearance),
  );
}

export function referenceRoute(
  link: Link,
  positions: Map<number, NodePosition>,
  targets: EndpointTargets,
  bend = 1,
): Route | undefined {
  const target = positions.get(link.target ?? -1);
  if (link.field === "first" || link.field === "last") {
    const field = link.field;
    const label = pointerPosition(field, positions, targets);
    const y = label.y + 9;
    if (!target) {
      const side = field === "first" ? -1 : 1;
      const offset =
        link.tone === "added" || link.tone === "removed" ? side * 24 : 0;
      const terminal = { x: label.x + offset, y: y + 22 };
      return {
        d: `M ${label.x + offset / 3} ${y} L ${terminal.x} ${terminal.y - nullMarker.height / 2}`,
        terminal,
      };
    }
    const end = target.x + pointerPort(field);
    if (end === label.x) return { d: `M ${label.x} ${y} V ${rowY - 4}` };
    const start = label.x + Math.sign(end - label.x) * 9;
    return {
      d: `M ${start} ${y} C ${start} ${y + 27} ${end} ${rowY - 45} ${end} ${rowY - 4}`,
    };
  }

  const owner = positions.get(link.owner ?? -1);
  if (!owner) return;
  const next = link.field === "next";
  const right = target ? target.slot > owner.slot : next;
  const y = rowY + (next ? 24 : 49);
  const x = owner.x + (right ? card.width : 0);

  if (!target) {
    const side = right ? 1 : -1;
    const terminal = { x: x + side * nullMarker.offset, y };
    return {
      d: `M ${x} ${y} H ${terminal.x - (side * nullMarker.width) / 2}`,
      terminal,
    };
  }

  const endX = target.x + (right ? -4 : card.width + 4);
  if (Math.abs(owner.slot - target.slot) === 1 || bend === 0)
    return { d: `M ${x} ${y} H ${endX}` };

  // During insertion, move the bypass ports around the card corners so the
  // old straight link can open into an arc without crossing either card.
  const edge = next ? rowY : rowY + card.height;
  const side = next ? -1 : 1;
  const aroundCorner = Math.min(1, bend * 2);
  const alongEdge = Math.max(0, bend * 2 - 1);
  const start = {
    x: interpolate(x, owner.x + (right ? card.width - 22 : 22), alongEdge),
    y: interpolate(y, edge, aroundCorner),
  };
  const end = {
    x: interpolate(endX, target.x + (right ? 22 : card.width - 22), alongEdge),
    y: interpolate(y, edge + side * 4, aroundCorner),
  };
  const controlY = interpolate(y, edge + side * curveHeight, bend);
  const controlStartX = interpolate(
    interpolate(start.x, end.x, 1 / 3),
    start.x,
    bend,
  );
  const controlEndX = interpolate(
    interpolate(start.x, end.x, 2 / 3),
    end.x,
    bend,
  );
  return {
    d: `M ${start.x} ${start.y} C ${controlStartX} ${controlY} ${controlEndX} ${controlY} ${end.x} ${end.y}`,
  };
}
