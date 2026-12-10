import { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion, useReducedMotion } from "motion/react";
import { LocateFixed, Minus, Plus } from "lucide-react";
import { useI18n } from "../../i18n/LocaleProvider";
import { eventExplanation } from "../../i18n/events";
import { elementLabel } from "../arraylist/presentation";
import type { LinkedSnapshot, Step, Trace } from "../../api/types";

export function LinkedDiagram({
  state,
  step,
  trace,
  cursor = 0,
  selected,
  select,
  animate,
}: {
  state: LinkedSnapshot;
  step?: Step;
  trace?: Trace;
  cursor?: number;
  selected?: number;
  select: (id: number) => void;
  animate: boolean;
}) {
  const { t, locale } = useI18n();
  const [zoom, setZoom] = useState(100);
  const viewport = useRef<HTMLDivElement>(null);
  const reduced = useReducedMotion();
  const duration = animate && !reduced ? 0.18 : 0;
  const visited = new Set<number>();
  for (let i = cursor; trace && i >= 0; i--) {
    const s = trace.steps[i];
    if (!s || s.event === "OPERATION_STARTED") break;
    if (typeof s.details.nodeId === "number") visited.add(s.details.nodeId);
  }
  const active = step?.details.nodeId;
  const center = (id: unknown) => {
    const area = viewport.current;
    const target =
      typeof id === "number" &&
      area?.querySelector<HTMLElement>(`[data-linked-id="${id}"]`);
    if (area && target) {
      const a = area.getBoundingClientRect(),
        b = target.getBoundingClientRect();
      if (b.left < a.left + 5 || b.right > a.right - 5)
        area.scrollLeft += b.left - a.left - (area.clientWidth - b.width) / 2;
    }
  };
  useEffect(() => center(active), [active, zoom]);
  useEffect(() => center(selected), [selected]);
  return (
    <section
      className="array-diagram panel linked-diagram"
      aria-label={t("linked.title")}
    >
      <div className="array-title">
        <h2>{t("linked.title")}</h2>
        <div className="linked-tools">
          <button
            aria-label={t("hashmap.Diagram.zoom_out")}
            disabled={zoom <= 60}
            onClick={() => setZoom(zoom - 20)}
          >
            <Minus size={16} />
          </button>
          <button
            aria-label={t("hashmap.Diagram.reset_zoom")}
            onClick={() => setZoom(100)}
          >
            {zoom}%
          </button>
          <button
            aria-label={t("hashmap.Diagram.zoom_in")}
            disabled={zoom >= 160}
            onClick={() => setZoom(zoom + 20)}
          >
            <Plus size={16} />
          </button>
          <button
            aria-label={t("linked.locate")}
            disabled={typeof active !== "number" && selected === undefined}
            onClick={() => center(active ?? selected)}
          >
            <LocateFixed size={16} />
          </button>
        </div>
      </div>
      <div
        className="linked-viewport"
        ref={viewport}
        tabIndex={0}
        role="region"
        aria-label={t("linked.title")}
      >
        <div className="linked-chain" style={{ fontSize: `${zoom}%` }}>
          {state.size === 0 && (
            <div className="linked-empty">
              <code>{"first = last = null"}</code>
              <span>{t("linked.empty")}</span>
            </div>
          )}
          <AnimatePresence initial={false} mode="popLayout">
            {state.nodes.map((node, index) => {
              const label = elementLabel(node.item);
              const ends = [
                state.first === node.id && "first",
                state.last === node.id && "last",
              ]
                .filter(Boolean)
                .join(" · ");
              const neighbor = state.nodes[index + 1];
              return (
                <motion.div
                  key={node.id}
                  className="linked-position"
                  layout={duration ? "position" : false}
                  initial={duration ? { opacity: 0, y: -10 } : false}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: duration ? 10 : 0 }}
                  transition={{ duration }}
                >
                  <button
                    data-linked-id={node.id}
                    aria-pressed={selected === node.id}
                    onClick={() => select(node.id)}
                    aria-label={`[${index}] #${node.id} ${label} · prev ${node.prev ?? "null"} · next ${node.next ?? "null"}`}
                    title={label}
                    className={`linked-node ${visited.has(node.id) ? "visited" : ""} ${active === node.id ? "active" : ""}`}
                  >
                    <span className="linked-end">{ends}</span>
                    <small>{`[${index}] · #${node.id}`}</small>
                    <motion.strong
                      key={label}
                      initial={duration ? { opacity: 0 } : false}
                      animate={{ opacity: 1 }}
                      transition={{ duration }}
                    >
                      {label}
                    </motion.strong>
                    <small>
                      {node.prev === null ? "prev ∅" : "prev"} ·{" "}
                      {node.next === null ? "next ∅" : "next"}
                    </small>
                  </button>
                  {neighbor && (
                    <motion.div
                      className="linked-arrows"
                      aria-hidden="true"
                      key={`${node.next}-${neighbor.prev}`}
                      initial={duration ? { opacity: 0 } : false}
                      animate={{ opacity: 1 }}
                      transition={{ duration }}
                    >
                      <span>{node.next === neighbor.id ? "next →" : "∅"}</span>
                      <span>{neighbor.prev === node.id ? "← prev" : "∅"}</span>
                    </motion.div>
                  )}
                </motion.div>
              );
            })}
          </AnimatePresence>
        </div>
      </div>
      {step && <p className="array-step">{eventExplanation(locale, step)}</p>}
    </section>
  );
}
