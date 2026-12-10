import { ClientError } from "../../i18n/errors";
import type { LinkedNode, LinkedSnapshot, SessionTrace, Trace } from "../types";

type Frame = Omit<LinkedSnapshot, "nodes" | "collection"> & {
  chainRef: number;
};
export interface CompactLinkedTrace extends Omit<SessionTrace, "trace"> {
  encoding: "linked-frames-v1";
  nodePool: LinkedNode[];
  chains: number[][];
  trace: Trace<Frame>;
}

export function validateLinkedSnapshot(s: LinkedSnapshot) {
  if (
    s.collection !== "LINKED_LIST" ||
    s.nodes.length !== s.size ||
    s.first !== (s.nodes[0]?.id ?? null) ||
    s.last !== (s.nodes.at(-1)?.id ?? null)
  )
    throw new ClientError("errors.corruptLink");
  const ids = new Set(s.nodes.map((n) => n.id));
  if (ids.size !== s.size) throw new ClientError("errors.ambiguousObject");
  s.nodes.forEach((n, i) => {
    if (!Number.isSafeInteger(n.id) || n.id <= 0)
      throw new ClientError("errors.corruptObject");
    // clear() can null out either pointer on a working frame.
    for (const [actual, expected] of [
      [n.prev, s.nodes[i - 1]?.id ?? null],
      [n.next, s.nodes[i + 1]?.id ?? null],
    ]) {
      if (actual !== expected && (s.phase !== "WORKING" || actual !== null))
        throw new ClientError("errors.corruptLink");
    }
  });
}

export function decodeLinkedTrace(response: CompactLinkedTrace): SessionTrace {
  if (
    response.schemaVersion !== 1 ||
    response.trace.schemaVersion !== 1 ||
    response.trace.collection !== "LINKED_LIST"
  )
    throw new ClientError("errors.traceVersion");
  const ref = <T>(pool: T[], i: number): T => {
    if (!Number.isInteger(i) || i < 0 || i >= pool.length)
      throw new ClientError("errors.corruptReference");
    return pool[i];
  };
  const chains = response.chains.map((chain) =>
    chain.map((i) => ref(response.nodePool, i)),
  );
  const frame = ({ chainRef, ...s }: Frame): LinkedSnapshot => {
    const snapshot: LinkedSnapshot = {
      ...s,
      collection: "LINKED_LIST",
      nodes: ref(chains, chainRef),
    };
    validateLinkedSnapshot(snapshot);
    return snapshot;
  };
  const { trace } = response;
  return {
    sessionId: response.sessionId,
    revision: response.revision,
    schemaVersion: response.schemaVersion,
    trace: {
      ...trace,
      before: frame(trace.before),
      committed: frame(trace.committed),
      steps: trace.steps.map((s) => ({ ...s, snapshot: frame(s.snapshot) })),
    },
  };
}
