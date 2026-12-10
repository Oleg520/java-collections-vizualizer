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

export function validateLinkedSnapshot({
  size,
  first,
  last,
  nodes,
}: Pick<LinkedSnapshot, "size" | "first" | "last" | "nodes">) {
  if (
    !Array.isArray(nodes) ||
    size !== nodes.length ||
    first !== (nodes[0]?.id ?? null) ||
    last !== (nodes.at(-1)?.id ?? null)
  )
    throw new ClientError("errors.corruptReference");
  const ids = new Set<number>();
  for (const [i, node] of nodes.entries()) {
    if (
      !Number.isSafeInteger(node.id) ||
      node.id < 1 ||
      ids.has(node.id) ||
      node.prev !== (nodes[i - 1]?.id ?? null) ||
      node.next !== (nodes[i + 1]?.id ?? null)
    )
      throw new ClientError("errors.corruptReference");
    ids.add(node.id);
  }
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
  const topologies = response.topologyPool.map(({ nodeRefs, ...s }) => {
    const topology = {
      ...s,
      nodes: nodeRefs.map((id) => ref(response.nodePool, id)),
    };
    validateLinkedSnapshot(topology);
    return topology;
  });
  const frame = ({ topologyRef, ...s }: Frame): LinkedSnapshot => {
    if (s.collection !== "LINKED_LIST")
      throw new ClientError("errors.traceFormat");
    return { ...s, ...ref(topologies, topologyRef) };
  };
  return {
    schemaVersion: response.schemaVersion,
    sessionId: response.sessionId,
    revision: response.revision,
    trace: {
      ...response.trace,
      before: frame(response.trace.before),
      committed: frame(response.trace.committed),
      steps: response.trace.steps.map((s) => ({
        ...s,
        snapshot: frame(s.snapshot),
      })),
    },
  };
}
