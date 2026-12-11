import {
  isLinked,
  type LinkedSnapshot,
  type Step,
  type Trace,
} from "../../api/types";

export const card = { width: 116, height: 72 };
const stride = 174;
const left = 36;
const chainY = 62;
const pendingY = 186;

export type Position = { x: number; y: number };
type LinkField = "first" | "last" | "prev" | "next";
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
      if (previous !== null)
        links.push({ field, owner, target: previous, tone: "removed" });
      if (target !== null) tone = "added";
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
  // Paint active references above neutral links that may reach the same port.
  return links
    .filter((link) => link.tone === "normal")
    .concat(links.filter((link) => link.tone !== "normal"));
}

export function linkPath(link: Link, positions: Map<number, Position>) {
  const target = positions.get(link.target ?? -1);
  if (link.field === "first" || link.field === "last") {
    if (!target) return undefined;
    const x = endpointX(link, positions);
    const port = target.x + (link.field === "first" ? 29 : 87);
    const sideways = (target.y - chainY) / (pendingY - chainY);
    const turn = 40 + (chainY + card.height + 16 - 40) * sideways;
    return `M ${x} 30 V ${turn} H ${port} V ${target.y - 5}`;
  }
  const owner = positions.get(link.owner ?? -1);
  if (!owner) return undefined;
  const next = link.field === "next";
  const direction = next ? 1 : -1;
  const x = owner.x + (next ? card.width : 0);
  const y = owner.y + (next ? 23 : 49);
  if (!target) return `M ${x} ${y} h ${direction * 17}`;
  const endX = target.x + (next ? -4 : card.width + 4);
  const endY = target.y + (next ? 23 : 49);
  if (owner.y === target.y && (target.x - owner.x) * direction === stride)
    return `M ${x} ${y} H ${endX}`;
  const out = x + direction * 13;
  const into = endX - direction * 13;
  const lane =
    owner.y === target.y
      ? next
        ? owner.y - 15
        : owner.y + card.height + 15
      : Math.min(owner.y, target.y) + card.height + 18;
  return `M ${x} ${y} H ${out} V ${lane} H ${into} V ${endY} H ${endX}`;
}

export function endpointX(link: Link, positions: Map<number, Position>) {
  const target = positions.get(link.target ?? -1);
  if (!target) return link.field === "first" ? 55 : 138;
  const lower = (target.y - chainY) / (pendingY - chainY);
  return (
    target.x + (link.field === "first" ? 29 - 57 * lower : 87 + 57 * lower)
  );
}
