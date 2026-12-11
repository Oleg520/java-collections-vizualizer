import { X } from "lucide-react";
import { isLinked, type CollectionSnapshot, type Step } from "../../api/types";
import { fieldLabel } from "../../i18n/fields";
import { russian, type Translator } from "../../i18n/locale";
import type { NodePosition } from "./layout";
import type { NodeSelection } from "../hashmap/identity";
import { elementLabel } from "../arraylist/presentation";

export type { NodeSelection };
export const selection = (id: number): NodeSelection => ({
  logicalId: id,
  preferredObjectId: id,
});

export function focusedNode(
  step: Step | undefined,
  positions: Map<number, NodePosition>,
) {
  if (!step) return;
  const { nodeId, targetId, fromNodeId, previousTargetId } = step.details;
  return [nodeId, targetId, fromNodeId, previousTargetId].find(
    (id): id is number => typeof id === "number" && positions.has(id),
  );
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
  ["constructor", "Node(prev, item, next)", t("linked.constructorNote")],
  [
    "mutation",
    "linkFirst / linkLast / linkBefore / unlinkFirst / unlinkLast / unlink / clear",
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
          {snapshot.phase === "COMMITTED" && (
            <div>
              <dt>{fieldLabel(t, "index")}</dt>
              <dd>{index}</dd>
            </div>
          )}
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
