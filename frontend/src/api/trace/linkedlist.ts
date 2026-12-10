import { ClientError } from "../../i18n/errors";
import type { LinkedNode, LinkedSnapshot, SessionTrace, Trace } from "../types";
interface Frame extends Omit<LinkedSnapshot, "nodes"> {
  chainRef: number;
}
export interface CompactLinkedTrace extends Omit<SessionTrace, "trace"> {
  encoding: "linked-frames-v1";
  nodePool: LinkedNode[];
  chainPool: number[][];
  trace: Trace<Frame>;
}
export function decodeLinkedTrace(response: CompactLinkedTrace): SessionTrace {
  function ref<T>(pool: T[], index: number): T {
    if (
      !Array.isArray(pool) ||
      !Number.isInteger(index) ||
      index < 0 ||
      index >= pool.length
    )
      throw new ClientError("errors.corruptReference");
    return pool[index];
  }
  function frame({ chainRef, ...s }: Frame): LinkedSnapshot {
    const nodes = ref(response.chainPool, chainRef).map((i) =>
      ref(response.nodePool, i),
    );
    const ids = new Set(nodes.map((n) => n.id));
    if (
      nodes.length !== s.size ||
      s.first !== (nodes[0]?.id ?? null) ||
      s.last !== (nodes.at(-1)?.id ?? null) ||
      (s.phase === "COMMITTED" &&
        nodes.some(
          (n, i) =>
            n.prev !== (nodes[i - 1]?.id ?? null) ||
            n.next !== (nodes[i + 1]?.id ?? null),
        )) ||
      ids.size !== nodes.length ||
      nodes.some(
        (n) =>
          (n.prev !== null && !ids.has(n.prev)) ||
          (n.next !== null && !ids.has(n.next)),
      )
    )
      throw new ClientError("errors.corruptReference");
    return { ...s, nodes };
  }
  return {
    ...response,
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
