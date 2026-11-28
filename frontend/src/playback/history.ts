import type { Trace } from "../api/types/index";

const HISTORY_LIMIT = 12;

export function appendTrace(history: Trace[], next: Trace): Trace[] {
  return [...history.slice(-(HISTORY_LIMIT - 1)), next];
}

export function nextHistoryIndex(length: number): number {
  return Math.min(length, HISTORY_LIMIT - 1);
}

export function clampTraceCursor(index: number, trace?: Trace): number {
  return Math.max(0, Math.min(index, (trace?.steps.length ?? 1) - 1));
}
