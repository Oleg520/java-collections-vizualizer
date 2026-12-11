import type { Operation } from "../api/types";
import { keyLabel, valueLabel } from "../features/hashmap/presentation";
import { elementLabel } from "../features/arraylist/presentation";

const linkedMethods = {
  LAST_INDEX_OF: "lastIndexOf",
  ADD_FIRST: "addFirst",
  ADD_LAST: "addLast",
  GET_FIRST: "getFirst",
  GET_LAST: "getLast",
  REMOVE_FIRST: "removeFirst",
  REMOVE_LAST: "removeLast",
};

export function operationLabel(op: Operation): string {
  const key = op.key ? keyLabel(op.key) : "";
  const element = op.element ? elementLabel(op.element) : "";
  const index = op.index ?? "";
  switch (op.type) {
    case "SCENARIO":
      return `demo / ${op.value}`;
    case "PUT":
      return `put(${key}, ${valueLabel(op.value)})`;
    case "GET":
    case "REMOVE":
      return `${op.type.toLowerCase()}(${key})`;
    case "ADD":
      return `add(${element})`;
    case "ADD_AT":
      return `add(${index}, ${element})`;
    case "GET_AT":
      return `get(${index})`;
    case "SET_AT":
      return `set(${index}, ${element})`;
    case "REMOVE_AT":
      return `remove(${index})`;
    case "INDEX_OF":
      return `indexOf(${element})`;
    case "REMOVE_OBJECT":
      return `remove((Object) ${element})`;
    case "LAST_INDEX_OF":
    case "ADD_FIRST":
    case "ADD_LAST":
    case "GET_FIRST":
    case "GET_LAST":
    case "REMOVE_FIRST":
    case "REMOVE_LAST":
      return `${linkedMethods[op.type]}(${element})`;
    case "ENSURE_CAPACITY":
      return `ensureCapacity(${op.minCapacity ?? ""})`;
    case "TRIM_TO_SIZE":
      return "trimToSize()";
    case "CLEAR":
    case "RESET":
      return `${op.type.toLowerCase()}()`;
  }
}
