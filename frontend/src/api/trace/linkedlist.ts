import { ClientError } from "../../i18n/errors";
import type { LinkedNode, LinkedSnapshot, SessionTrace, Trace } from "../types";

type Topology = Pick<LinkedSnapshot, "size" | "first" | "last"> & {
  nodeRefs: number[];
};
type Frame = Pick<LinkedSnapshot, "phase" | "collection"> & {
  topologyRef: number;
};
export interface CompactLinkedTrace extends Omit<SessionTrace, "trace"> {
  encoding: "linked-frames-v1";
  topologyPool: Topology[];
  nodePool: LinkedNode[];
  trace: Trace<Frame>;
}

const linkageLimit = 128;

function corrupt(): never {
  throw new ClientError("errors.corruptReference");
}

function validateWorking({
  size,
  first,
  last,
  nodes,
}: Omit<LinkedSnapshot, "collection" | "phase">) {
  if (
    !Array.isArray(nodes) ||
    nodes.length > linkageLimit ||
    !Number.isInteger(size) ||
    size < 0 ||
    size > linkageLimit
  )
    corrupt();

  const ids = new Set<number>();
  for (const node of nodes) {
    if (
      !node ||
      !Number.isSafeInteger(node.id) ||
      node.id < 1 ||
      ids.has(node.id)
    )
      corrupt();
    const element = node.element;
    if (
      !element ||
      !(
        (element.type === "NULL" && element.value === null) ||
        (element.type === "STRING" &&
          typeof element.value === "string" &&
          element.value.length <= 128) ||
        (element.type === "INTEGER" &&
          typeof element.value === "string" &&
          /^-?(0|[1-9]\d{0,9})$/.test(element.value) &&
          Number(element.value) >= -2147483648 &&
          Number(element.value) <= 2147483647)
      )
    )
      corrupt();
    ids.add(node.id);
  }
  const resolves = (id: number | null) => id === null || ids.has(id);
  if (
    !resolves(first) ||
    !resolves(last) ||
    nodes.some(({ prev, next }) => !resolves(prev) || !resolves(next))
  )
    corrupt();
}

function validateCommitted({
  size,
  first,
  last,
  nodes,
}: Omit<LinkedSnapshot, "collection" | "phase">) {
  // COMMITTED uses chain order on the wire. Checking both links against that order
  // also excludes cycles and objects outside the chain.
  if (
    size !== nodes.length ||
    first !== (nodes[0]?.id ?? null) ||
    last !== (nodes.at(-1)?.id ?? null) ||
    nodes.some(
      (node, i) =>
        node.prev !== (nodes[i - 1]?.id ?? null) ||
        node.next !== (nodes[i + 1]?.id ?? null),
    )
  )
    corrupt();
}

export function validateLinkedSnapshot(snapshot: LinkedSnapshot) {
  if (
    snapshot?.collection !== "LINKED_LIST" ||
    (snapshot.phase !== "WORKING" && snapshot.phase !== "COMMITTED")
  )
    throw new ClientError("errors.traceFormat");
  validateWorking(snapshot);
  if (snapshot.phase === "COMMITTED") validateCommitted(snapshot);
}

function validateTraceBoundary(trace: Trace<LinkedSnapshot>) {
  const end = trace.steps.at(-1)?.snapshot;
  if (
    trace.before.phase !== "COMMITTED" ||
    trace.committed.phase !== "COMMITTED" ||
    trace.steps.some(
      (step) =>
        (step.event === "OPERATION_COMPLETED") !==
        (step.snapshot.phase === "COMMITTED"),
    ) ||
    !end ||
    end.phase !== "COMMITTED" ||
    end.size !== trace.committed.size ||
    end.first !== trace.committed.first ||
    end.last !== trace.committed.last ||
    (end.nodes !== trace.committed.nodes &&
      end.nodes.some((node, i) => {
        const other = trace.committed.nodes[i];
        return (
          node.id !== other.id ||
          node.prev !== other.prev ||
          node.next !== other.next ||
          node.element.type !== other.element.type ||
          node.element.value !== other.element.value
        );
      }))
  )
    corrupt();
}

export function validateFullLinkedTrace(trace: Trace<LinkedSnapshot>) {
  validateLinkedSnapshot(trace.before);
  for (const step of trace.steps) validateLinkedSnapshot(step.snapshot);
  validateLinkedSnapshot(trace.committed);
  validateTraceBoundary(trace);
}

export function decodeLinkedTrace(response: CompactLinkedTrace): SessionTrace {
  if (response.schemaVersion !== 1 || response.trace.schemaVersion !== 1)
    throw new ClientError("errors.traceVersion");
  if (response.trace.collection !== "LINKED_LIST")
    throw new ClientError("errors.traceFormat");

  const ref = <T>(pool: T[], index: number): T => {
    if (!Number.isInteger(index) || index < 0 || index >= pool.length)
      throw new ClientError("errors.corruptReference");
    return pool[index];
  };
  if (
    !Array.isArray(response.topologyPool) ||
    !Array.isArray(response.nodePool)
  )
    corrupt();
  const topologies = response.topologyPool.map(({ nodeRefs, ...s }) => {
    if (!Array.isArray(nodeRefs) || nodeRefs.length > linkageLimit) corrupt();
    const topology = {
      ...s,
      nodes: nodeRefs.map((id) => ref(response.nodePool, id)),
    };
    validateWorking(topology);
    return topology;
  });
  const committedRefs = new Set<number>();
  const frame = ({ topologyRef, phase, collection }: Frame): LinkedSnapshot => {
    if (
      collection !== "LINKED_LIST" ||
      (phase !== "WORKING" && phase !== "COMMITTED")
    )
      throw new ClientError("errors.traceFormat");
    const topology = ref(topologies, topologyRef);
    if (phase === "COMMITTED" && !committedRefs.has(topologyRef)) {
      validateCommitted(topology);
      committedRefs.add(topologyRef);
    }
    return { phase, collection, ...topology };
  };
  const trace = {
    ...response.trace,
    before: frame(response.trace.before),
    committed: frame(response.trace.committed),
    steps: response.trace.steps.map((s) => ({
      ...s,
      snapshot: frame(s.snapshot),
    })),
  };
  validateTraceBoundary(trace);
  return {
    schemaVersion: response.schemaVersion,
    sessionId: response.sessionId,
    revision: response.revision,
    trace,
  };
}
