import type { Operation } from "../api/types";
import { keyLabel, valueLabel } from "../features/hashmap/presentation";
import { elementLabel } from "../features/arraylist/presentation";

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
    case "REMOVE_ELEMENT":
      return `remove(${element})`;
    case "LAST_INDEX_OF":
      return `lastIndexOf(${element})`;
    case "ADD_FIRST":
      return `addFirst(${element})`;
    case "GET_FIRST":
      return `getFirst()`;
    case "REMOVE_FIRST":
      return `removeFirst()`;
    case "ADD_LAST":
      return `addLast(${element})`;
    case "GET_LAST":
      return `getLast()`;
    case "REMOVE_LAST":
      return `removeLast()`;
    case "INDEX_OF":
      return `indexOf(${element})`;
    case "ENSURE_CAPACITY":
      return `ensureCapacity(${op.minCapacity ?? ""})`;
    case "TRIM_TO_SIZE":
      return "trimToSize()";
    case "CLEAR":
    case "RESET":
      return `${op.type.toLowerCase()}()`;
  }
}
