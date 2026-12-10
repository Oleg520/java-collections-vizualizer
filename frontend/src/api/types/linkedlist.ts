export type LinkedCommand =
  | "ADD"
  | "ADD_AT"
  | "GET_AT"
  | "SET_AT"
  | "REMOVE_AT"
  | "REMOVE_VALUE"
  | "INDEX_OF"
  | "LAST_INDEX_OF"
  | "ADD_FIRST"
  | "GET_FIRST"
  | "REMOVE_FIRST"
  | "ADD_LAST"
  | "GET_LAST"
  | "REMOVE_LAST"
  | "CLEAR"
  | "RESET";
export interface LinkedNode {
  id: number;
  element: import("./arraylist").Element;
  prevId: number | null;
  nextId: number | null;
}
export interface LinkedSnapshot {
  collection: "LINKED_LIST";
  phase: "WORKING" | "COMMITTED";
  size: number;
  capacity: number;
  firstId: number | null;
  lastId: number | null;
  nodes: LinkedNode[];
}
export interface CompactLinkedTrace {
  schemaVersion: number;
  sessionId: string;
  revision: number;
  encoding: "linked-nodes-v1";
  trace: Omit<
    import("./common").Trace<number>,
    "before" | "committed" | "steps"
  > & {
    before: number;
    committed: number;
    steps: (Omit<import("./common").Step<number>, "snapshot"> & {
      snapshot: number;
    })[];
  };
  framePool: {
    collection: "LINKED_LIST";
    phase: "WORKING" | "COMMITTED";
    size: number;
    capacity: number;
    firstId: number | null;
    lastId: number | null;
    nodes: number[];
  }[];
  nodePool: LinkedNode[];
}
