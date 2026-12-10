import { ClientError } from "../../i18n/errors";
import type { SessionTrace, Snapshot } from "../types";
import {
  decodeHashMapTrace,
  validatePhysicalSnapshot,
  type CompactSessionTrace,
} from "./hashmap";
import { decodeArrayTrace, type CompactArrayTrace } from "./arraylist";
import {
  decodeLinkedTrace,
  validateLinkedSnapshot,
  type CompactLinkedTrace,
} from "./linkedlist";
import type { LinkedSnapshot } from "../types";
export type { CompactLinkedTrace } from "./linkedlist";
export type { CompactSessionTrace, Frame } from "./hashmap";
export type { CompactArrayTrace, ArrayFrame } from "./arraylist";

export function decodeTrace(
  response:
    | SessionTrace
    | CompactSessionTrace
    | CompactArrayTrace
    | CompactLinkedTrace,
): SessionTrace {
  if (!("encoding" in response)) {
    if (
      response.trace.collection === "HASH_MAP" &&
      (response.schemaVersion !== 2 || response.trace.schemaVersion !== 2)
    )
      throw new ClientError("errors.traceVersion");
    if (response.trace.collection === "HASH_MAP") {
      validatePhysicalSnapshot(response.trace.before as Snapshot);
      response.trace.steps.forEach((s) =>
        validatePhysicalSnapshot(s.snapshot as Snapshot),
      );
      validatePhysicalSnapshot(response.trace.committed as Snapshot);
    }
    if (response.trace.collection === "LINKED_LIST") {
      if (response.schemaVersion !== 1 || response.trace.schemaVersion !== 1)
        throw new ClientError("errors.traceVersion");
      for (const snapshot of [
        response.trace.before,
        ...response.trace.steps.map((s) => s.snapshot),
        response.trace.committed,
      ])
        validateLinkedSnapshot(snapshot as LinkedSnapshot);
    }
    return response;
  }
  if (response.encoding === "linked-frames-v1")
    return decodeLinkedTrace(response);
  if (response.encoding === "array-frames-v1")
    return decodeArrayTrace(response);
  if (response.encoding === "node-table-v2")
    return decodeHashMapTrace(response);
  throw new ClientError("errors.traceFormat");
}
