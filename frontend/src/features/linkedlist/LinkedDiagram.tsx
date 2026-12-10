import { useEffect, useRef, useState } from "react";
import { AnimatePresence, motion, useReducedMotion } from "motion/react";
import type { LinkedNode, LinkedSnapshot, Step, Trace } from "../../api/types";
import { useI18n } from "../../i18n/LocaleProvider";
import { eventExplanation } from "../../i18n/events";

const valueLabel = (n: LinkedNode) =>
  n.element.type === "NULL"
    ? "null"
    : n.element.type === "STRING"
      ? JSON.stringify(n.element.value)
      : (n.element.value ?? "");
export function LinkedDiagram({
  state,
  step,
  selectedId,
  onSelect,
  playing = false,
  trace,
  cursor,
}: {
  state: LinkedSnapshot;
  step?: Step;
  selectedId?: number;
  onSelect: (
    id: { logicalId: number; preferredObjectId: number } | undefined,
  ) => void;
  playing?: boolean;
  trace?: Trace;
  cursor?: number;
}) {
  const { locale, t } = useI18n();
  const en = locale === "en";
  const reduced = useReducedMotion();
  const [zoom, setZoom] = useState(1);
  const scroll = useRef<HTMLDivElement>(null);
  const node = state.nodes.find((n) => n.id === selectedId);
  const current = Number(
    step?.details.nodeId ??
      step?.details.toNodeId ??
      step?.details.fromNodeId ??
      -1,
  );
  const route = new Set<number>();
  for (const s of trace?.steps.slice(0, (cursor ?? -1) + 1) ?? []) {
    const id = s.details.nodeId ?? s.details.toNodeId;
    if (typeof id === "number") route.add(id);
    const from = s.details.fromNodeId;
    if (typeof from === "number") route.add(from);
  }
  useEffect(() => {
    if (current > 0)
      scroll.current
        ?.querySelector<HTMLElement>(`[data-node-id="${current}"]`)
        ?.scrollIntoView({
          block: "nearest",
          inline: "center",
          behavior: reduced ? "instant" : "smooth",
        });
  }, [current, reduced]);
  const move = (id: number | null) => {
    if (id !== null) {
      onSelect({ logicalId: id, preferredObjectId: id });
      scroll.current
        ?.querySelector<HTMLElement>(`[data-node-id="${id}"]`)
        ?.scrollIntoView({
          block: "nearest",
          inline: "center",
          behavior: reduced ? "instant" : "smooth",
        });
    }
  };
  return (
    <section
      className="panel linked-diagram"
      aria-label={en ? "LinkedList node chain" : "Цепочка узлов LinkedList"}
    >
      <header className="linked-heading">
        <div>
          <h2>LinkedList</h2>
          <span className="eyebrow">
            {en ? "DOUBLY LINKED NODES" : "ДВУСВЯЗНЫЕ УЗЛЫ"}
          </span>
        </div>
        <div className="linked-zoom">
          <button
            aria-label={en ? "Zoom out" : "Уменьшить"}
            onClick={() => setZoom((z) => Math.max(0.65, z - 0.1))}
          >
            −
          </button>
          <span>{Math.round(zoom * 100)}%</span>
          <button
            aria-label={en ? "Zoom in" : "Увеличить"}
            onClick={() => setZoom((z) => Math.min(1.6, z + 0.1))}
          >
            +
          </button>
          <button onClick={() => setZoom(1)}>{en ? "Fit" : "Сброс"}</button>
        </div>
      </header>
      <div
        className="linked-scroll"
        ref={scroll}
        tabIndex={0}
        aria-label={en ? "Scrollable node chain" : "Прокручиваемая цепочка узлов"}
        aria-describedby="linked-scroll-hint"
        onKeyDown={(event) => {
          if (event.target !== event.currentTarget) return;
          const element = scroll.current;
          if (!element) return;
          const behavior = reduced ? "instant" : "smooth";
          const distance = Math.max(100, Math.round(element.clientWidth * 0.75));
          if (event.key === "ArrowLeft" || event.key === "ArrowRight") {
            event.preventDefault();
            element.scrollBy({
              left: event.key === "ArrowRight" ? distance : -distance,
              behavior,
            });
          } else if (event.key === "Home" || event.key === "End") {
            event.preventDefault();
            element.scrollTo({
              left: event.key === "End" ? element.scrollWidth : 0,
              behavior,
            });
          }
        }}
      >
        <div
          className="linked-chain"
          style={{ transform: `scale(${zoom})`, transformOrigin: "left top" }}
        >
          {state.size === 0 ? (
            <div className="linked-empty">
              <strong>{t("linkedlist.empty.first_null")}</strong>
              <span>∅</span>
              <strong>{t("linkedlist.empty.last_null")}</strong>
              <p>{en ? "The list has no nodes" : "Список пуст"}</p>
            </div>
          ) : (
            <>
              <div className="linked-ends">
                <span>
                  {t("linkedlist.first_link", { "0": state.firstId })}
                </span>
                <span>{t("linkedlist.last_link", { "0": state.lastId })}</span>
              </div>
              <div className="linked-nodes">
                <AnimatePresence initial={false}>
                  {state.nodes.map((n, i) => {
                    const active = current === n.id;
                    const visited = route.has(n.id);
                    return (
                      <motion.div
                        layout={playing && !reduced}
                        initial={reduced ? false : { opacity: 0, scale: 0.94 }}
                        animate={{ opacity: 1, scale: 1 }}
                        exit={reduced ? undefined : { opacity: 0, scale: 0.9 }}
                        transition={{ duration: 0.16 }}
                        className={`linked-node-wrap ${visited ? "visited" : ""}`}
                        key={n.id}
                      >
                        <div
                          className="linked-prev"
                          aria-label={en ? "prev link" : "ссылка prev"}
                        >
                          <span>{t("linkedlist.prev")}</span>
                          <b>{n.prevId === null ? "∅" : `#${n.prevId}`}</b>
                          <i>←</i>
                        </div>
                        <button
                          data-node-id={n.id}
                          className={`linked-node ${active ? "active" : ""} ${selectedId === n.id ? "selected" : ""}`}
                          aria-pressed={selectedId === n.id}
                          aria-label={`${en ? "Node" : "Узел"} ${i}, ${valueLabel(n)}, #${n.id}`}
                          onClick={() =>
                            onSelect(
                              selectedId === n.id
                                ? undefined
                                : { logicalId: n.id, preferredObjectId: n.id },
                            )
                          }
                        >
                          <span className="linked-index">[{i}]</span>
                          <AnimatePresence mode="wait" initial={false}>
                            <motion.strong
                              key={`${n.element.type}:${n.element.value ?? "null"}`}
                              initial={reduced ? false : { opacity: 0.3, y: 3 }}
                              animate={{ opacity: 1, y: 0 }}
                              exit={reduced ? undefined : { opacity: 0, y: -3 }}
                            >
                              {valueLabel(n)}
                            </motion.strong>
                          </AnimatePresence>
                          <small>
                            {n.element.type} · #{n.id}
                          </small>
                        </button>
                        <div
                          className="linked-next"
                          aria-label={en ? "next link" : "ссылка next"}
                        >
                          <i>→</i>
                          <b>{n.nextId === null ? "∅" : `#${n.nextId}`}</b>
                          <span>{t("linkedlist.next")}</span>
                        </div>
                      </motion.div>
                    );
                  })}
                </AnimatePresence>
              </div>
            </>
          )}
        </div>
      </div>
      <span id="linked-scroll-hint" className="sr-only">
        {t("linkedlist.scroll_hint")}
      </span>
      {step && (
        <p className="linked-event" aria-live="polite">
          {eventExplanation(locale, step)}
        </p>
      )}
      {node && (
        <aside className="linked-inspector">
          <strong>
            {en ? "Node inspector" : "Инспектор узла"} · #{node.id}
          </strong>
          <span>
            {en ? "index" : "индекс"}:{" "}
            {state.nodes.findIndex((n) => n.id === node.id)} ·{" "}
            {node.element.type} · {valueLabel(node)}
          </span>
          <div>
            <button
              disabled={node.prevId === null}
              onClick={() => move(node.prevId)}
            >
              {en ? "Go to prev" : "К prev"}{" "}
              {node.prevId === null ? "∅" : `#${node.prevId}`}
            </button>
            <button
              disabled={node.nextId === null}
              onClick={() => move(node.nextId)}
            >
              {en ? "Go to next" : "К next"}{" "}
              {node.nextId === null ? "∅" : `#${node.nextId}`}
            </button>
          </div>
        </aside>
      )}
    </section>
  );
}
