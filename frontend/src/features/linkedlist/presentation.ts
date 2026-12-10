import type { LinkedSnapshot, Trace } from "../../api/types";
import { russian, type Translator } from "../../i18n/locale";
import type { Element } from "../../api/types";

const label = (e: Element) =>
  e.type === "NULL"
    ? "null"
    : e.type === "STRING"
      ? JSON.stringify(e.value)
      : (e.value ?? "");
export const algorithm = (t: Translator = russian) => [
  ["traversal", "node(i)", t("linkedlist.algorithm.traversal")],
  ["links", "x = x.next / x.prev", t("linkedlist.algorithm.links")],
  ["mutation", "link / unlink", t("linkedlist.algorithm.mutation")],
];
export function resultText(trace: Trace, _t: Translator = russian) {
  const r = trace.result;
  if (r.kind === "ELEMENT" && r.element) return label(r.element);
  if (r.kind === "INT") return String(r.intValue);
  if (r.kind === "BOOLEAN") return String(r.booleanValue);
  return r.kind === "RESET" ? "LinkedList" : "void";
}
export function metrics(snapshot: LinkedSnapshot, t: Translator = russian) {
  return [
    {
      label: "size",
      value: snapshot.size,
      caption: t("linkedlist.metrics.nodes"),
    },
    {
      label: "first",
      value: snapshot.firstId === null ? "∅" : `#${snapshot.firstId}`,
      caption: t("linkedlist.metrics.head"),
    },
    {
      label: "last",
      value: snapshot.lastId === null ? "∅" : `#${snapshot.lastId}`,
      caption: t("linkedlist.metrics.tail"),
    },
    {
      label: "limit",
      value: snapshot.capacity,
      caption: t("linkedlist.metrics.teaching_limit"),
    },
  ];
}
