import { X } from "lucide-react";
import { isLinked, type CollectionSnapshot, type Trace } from "../../api/types";
import { fieldLabel } from "../../i18n/fields";
import { russian, type Translator } from "../../i18n/locale";
import type { NodeSelection } from "../hashmap/identity";
import { elementLabel } from "../arraylist/presentation";

export type { NodeSelection };
export const selection = (id: number): NodeSelection => ({
  logicalId: id,
  preferredObjectId: id,
});

export function routeAt(trace?: Trace, cursor = -1) {
  const visited = new Set<number>();
  const hops = new Set<string>();
  let active: number | undefined;
  for (let i = cursor; trace && i >= 0; i--) {
    const step = trace.steps[i];
    if (!step || step.event === "OPERATION_STARTED") break;
    const { nodeId, fromNodeId, direction, next, prev } = step.details;
    if (typeof nodeId === "number") visited.add(nodeId);
    if (step.event === "LINKED_HOP" && typeof fromNodeId === "number") {
      visited.add(fromNodeId);
      hops.add(`${fromNodeId}:${direction}:${nodeId}`);
    }
    if (active === undefined) {
      const current =
        step.event === "LINKED_REMOVED"
          ? (next ?? prev)
          : (nodeId ?? fromNodeId);
      if (typeof current === "number") active = current;
    }
  }
  const state = trace?.steps[cursor]?.snapshot;
  if (
    !state ||
    !isLinked(state) ||
    !state.nodes.some((node) => node.id === active)
  )
    active = undefined;
  return { active, visited, hops };
}

export const algorithm = (t: Translator = russian) => [
  ["operation", "LinkedList<E>", t("linked.operationNote")],
  [
    "traversal",
    "index < (size >> 1) ? first : last",
    t("linked.traversalNote"),
  ],
  ["index", "0 ≤ index < size (add: ≤ size)", t("linked.indexNote")],
  ["search", "indexOf / lastIndexOf / remove(Object)", t("linked.searchNote")],
  [
    "mutation",
    "linkFirst / linkLast / linkBefore / unlink / clear",
    t("linked.mutationNote"),
  ],
];

export function selectedDetails(
  snapshot: CollectionSnapshot | undefined,
  id: NodeSelection | undefined,
  close: () => void,
  onSelect?: (selection: NodeSelection) => void,
  t: Translator = russian,
) {
  if (!snapshot || !isLinked(snapshot) || !id) return;
  const index = snapshot.nodes.findIndex((n) => n.id === id.logicalId);
  const node = snapshot.nodes[index];
  if (!node) return;
  return {
    title: `${t("nodeTitle")} #${node.id}`,
    content: (
      <>
        <button
          type="button"
          className="icon-button"
          aria-label={t("linked.close")}
          onClick={close}
        >
          <X size={16} />
        </button>
        <dl>
          <div>
            <dt>{fieldLabel(t, "index")}</dt>
            <dd>{index}</dd>
          </div>
          <div>
            <dt>{fieldLabel(t, "type")}</dt>
            <dd>{node.element.type}</dd>
          </div>
          <div>
            <dt>{fieldLabel(t, "value")}</dt>
            <dd>
              <code className="linked-detail-value">
                {elementLabel(node.element)}
              </code>
            </dd>
          </div>
          {(["prev", "next"] as const).map((link) => {
            const target = node[link];
            return (
              <div key={link}>
                <dt>{fieldLabel(t, link)}</dt>
                <dd>
                  {target !== null && onSelect ? (
                    <button
                      type="button"
                      className="node-reference"
                      aria-label={t("linked.follow", { link, id: target })}
                      onClick={() => onSelect(selection(target))}
                    >
                      #{target} ↗
                    </button>
                  ) : (
                    <code>{target === null ? "null" : `#${target}`}</code>
                  )}
                </dd>
              </div>
            );
          })}
        </dl>
      </>
    ),
  };
}
