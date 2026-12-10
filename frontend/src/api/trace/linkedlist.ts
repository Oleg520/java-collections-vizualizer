import { ClientError } from "../../i18n/errors";
import type { LinkedSnapshot } from "../types";
import type { SessionTrace } from "../types";
import type { CompactLinkedTrace } from "../types/linkedlist";
export type { CompactLinkedTrace } from "../types/linkedlist";

export function decodeLinkedTrace(response: CompactLinkedTrace): SessionTrace {
  const ref = <T>(pool: T[], index: number): T => {
    if (!Number.isInteger(index) || index < 0 || index >= pool.length)
      throw new ClientError("errors.corruptReference");
    return pool[index];
  };
  const frames = response.framePool.map(
    (frame): LinkedSnapshot => ({
      ...frame,
      nodes: frame.nodes.map((index) => ref(response.nodePool, index)),
    }),
  );
  const frame = (i: number) => ref(frames, i);
  return {
    schemaVersion: response.schemaVersion,
    sessionId: response.sessionId,
    revision: response.revision,
    trace: {
      ...response.trace,
      before: frame(response.trace.before),
      committed: frame(response.trace.committed),
      steps: response.trace.steps.map((step) => ({
        ...step,
        snapshot: frame(step.snapshot),
      })),
    },
  };
}
