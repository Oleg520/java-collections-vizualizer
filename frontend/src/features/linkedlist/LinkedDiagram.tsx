import { useEffect, useRef, useState } from "react";
import { motion, AnimatePresence, useReducedMotion } from "motion/react";
import type { LinkedSnapshot, Step, Trace } from "../../api/types";
import type { NodeSelection } from "../hashmap/identity";
import { elementLabel } from "../arraylist/presentation";
import { useI18n } from "../../i18n/LocaleProvider";

export function LinkedDiagram({
  state,
  step,
  trace,
  cursor,
  selectedId,
  onSelect,
}: {
  state: LinkedSnapshot;
  step?: Step;
  trace?: Trace;
  cursor?: number;
  selectedId?: NodeSelection;
  onSelect: (id: NodeSelection | undefined) => void;
}) {
  const { locale } = useI18n();
  const reduced = useReducedMotion();
  const visited = new Set<number>();
  for (const frame of trace?.steps.slice(0, (cursor ?? -1) + 1) ?? []) {
    if (frame.event === "OPERATION_STARTED") visited.clear();
    if (frame.event === "LINK_FOLLOWED") {
      if (typeof frame.details.from === "number")
        visited.add(frame.details.from);
      if (typeof frame.details.to === "number") visited.add(frame.details.to);
    }
    if (
      frame.event === "ELEMENT_COMPARED" &&
      typeof frame.details.nodeId === "number"
    )
      visited.add(frame.details.nodeId);
  }
  const indices = new Map<number, number>();
  const nodesById = new Map(state.nodes.map((node) => [node.id, node]));
  let current = state.first;
  while (current !== null && nodesById.has(current) && !indices.has(current)) {
    indices.set(current, indices.size);
    current = nodesById.get(current)?.next ?? null;
  }
  const [zoom, setZoom] = useState(1);
  const active = Number(step?.details.nodeId ?? step?.details.to ?? -1);
  const activeRef = useRef<HTMLButtonElement>(null);
  const selectedRef = useRef<HTMLButtonElement>(null);
  useEffect(() => {
    activeRef.current?.scrollIntoView({ block: "nearest", inline: "nearest" });
  }, [active]);
  useEffect(() => {
    selectedRef.current?.scrollIntoView({
      block: "nearest",
      inline: "nearest",
    });
  }, [selectedId?.logicalId]);
  return (
    <section className="linked-diagram panel" aria-label={"LinkedList"}>
      <div className="linked-tools">
        <button
          type="button"
          onClick={() => setZoom(Math.max(0.5, zoom - 0.1))}
          aria-label={locale === "ru" ? "Уменьшить" : "Zoom out"}
        >
          −
        </button>
        <span>{Math.round(zoom * 100)}%</span>
        <button
          type="button"
          onClick={() => setZoom(Math.min(2, zoom + 0.1))}
          aria-label={locale === "ru" ? "Увеличить" : "Zoom in"}
        >
          +
        </button>
      </div>
      <div className="linked-scroll">
        <div className="linked-chain" style={{ fontSize: `${zoom}em` }}>
          {state.nodes.length === 0 ? (
            <div className="linked-empty">
              {"first → null"}
              <br />
              {"last → null"}
            </div>
          ) : (
            <>
              <div className="linked-terminal">{"null ← prev"}</div>
              <AnimatePresence initial={false}>
                {state.nodes.map((node, i) => (
                  <motion.div
                    layout={!reduced}
                    initial={reduced ? false : { opacity: 0, scale: 0.8 }}
                    animate={{ opacity: 1, scale: 1 }}
                    exit={reduced ? undefined : { opacity: 0, scale: 0.8 }}
                    transition={{ duration: 0.2 }}
                    className="linked-pair"
                    key={node.id}
                  >
                    <div className="linked-node-wrap">
                      <div className="linked-pointers">
                        {node.id === state.first && "first ↓"}{" "}
                        {node.id === state.last && "last ↓"}
                      </div>
                      <button
                        ref={(element) => {
                          if (node.id === active) activeRef.current = element;
                          if (node.id === selectedId?.logicalId)
                            selectedRef.current = element;
                        }}
                        type="button"
                        className={`linked-node ${active === node.id ? "active" : ""} ${visited.has(node.id) ? "visited" : ""} ${selectedId?.logicalId === node.id ? "selected" : ""}`}
                        onClick={() =>
                          onSelect(
                            selectedId?.logicalId === node.id
                              ? undefined
                              : {
                                  logicalId: node.id,
                                  preferredObjectId: node.id,
                                },
                          )
                        }
                      >
                        <small>
                          [{indices.get(node.id) ?? "—"}] · #{node.id}
                        </small>
                        <motion.strong
                          key={`${node.element.type}:${node.element.value}`}
                          initial={reduced ? false : { opacity: 0 }}
                          animate={{ opacity: 1 }}
                        >
                          {elementLabel(node.element)}
                        </motion.strong>
                      </button>
                    </div>
                    {i < state.nodes.length - 1 && (
                      <div
                        className="linked-arrows"
                        aria-label={"next and prev"}
                      >
                        <motion.span
                          key={`next:${node.next}`}
                          initial={reduced ? false : { opacity: 0 }}
                          animate={{ opacity: 1 }}
                        >
                          {node.next === state.nodes[i + 1]?.id
                            ? "next →"
                            : "next → null"}
                        </motion.span>
                        <motion.span
                          key={`prev:${state.nodes[i + 1]?.prev}`}
                          initial={reduced ? false : { opacity: 0 }}
                          animate={{ opacity: 1 }}
                        >
                          {state.nodes[i + 1]?.prev === node.id
                            ? "← prev"
                            : "null ← prev"}
                        </motion.span>
                      </div>
                    )}
                  </motion.div>
                ))}
              </AnimatePresence>
              <div className="linked-terminal">{"next → null"}</div>
            </>
          )}
        </div>
      </div>
    </section>
  );
}
