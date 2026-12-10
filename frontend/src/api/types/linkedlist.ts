import type { Element } from "./arraylist";
export type LinkedCommand =
  | "REMOVE_ELEMENT"
  | "LAST_INDEX_OF"
  | "ADD_FIRST"
  | "GET_FIRST"
  | "REMOVE_FIRST"
  | "ADD_LAST"
  | "GET_LAST"
  | "REMOVE_LAST";
export interface LinkedNode {
  id: number;
  element: Element;
  prev: number | null;
  next: number | null;
}
export interface LinkedSnapshot {
  collection: "LINKED_LIST";
  phase: "WORKING" | "COMMITTED";
  size: number;
  capacity: number;
  first: number | null;
  last: number | null;
  nodes: LinkedNode[];
}
