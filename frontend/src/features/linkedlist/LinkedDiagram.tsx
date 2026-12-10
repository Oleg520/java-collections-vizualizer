import { useLayoutEffect, useRef, useState } from "react";
import { AnimatePresence, motion, useReducedMotion } from "motion/react";
import { Minus, Plus, LocateFixed } from "lucide-react";
import type { LinkedSnapshot, Step, Trace } from "../../api/types";
import { isLinked } from "../../api/types";
import { useI18n } from "../../i18n/LocaleProvider";
import { elementLabel } from "../arraylist/presentation";
import { routeAt, selection, type NodeSelection } from "./presentation";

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
  const { t } = useI18n();
  const reduced = useReducedMotion();
  const scroller = useRef<HTMLDivElement>(null);
  const [zoom, setZoom] = useState(100);
  const route = routeAt(trace, cursor);
  const selected = selectedId?.logicalId;
  const previous =
    cursor === undefined || !trace
      ? undefined
      : cursor > 0
        ? trace.steps[cursor - 1]?.snapshot
        : trace.before;
  const oldNodes =
    previous && isLinked(previous) && previous.nodes !== state.nodes
      ? new Map(previous.nodes.map((node) => [node.id, node]))
      : undefined;
  const active = route.active ?? selected;
  const follow = (id: number | undefined) => {
    const box = scroller.current;
    const node = box?.querySelector(`[data-linked-id="${id}"]`);
    if (!box || !node) return;
    const viewport = box.getBoundingClientRect();
    const card = node.getBoundingClientRect();
    if (card.left >= viewport.left && card.right <= viewport.right) return;
    box.scrollLeft +=
      card.left + card.width / 2 - viewport.left - viewport.width / 2;
  };

  useLayoutEffect(
    () => follow(route.active),
    [route.active, zoom, state.nodes],
  );
  useLayoutEffect(() => follow(selected), [selected]);

  return (
    <section
      className="panel array-diagram linked-diagram"
      aria-label={t("linked.chain")}
    >
      <div className="array-title">
        <h2>{t("linked.chain")}</h2>
        <div className="zoom-controls">
          <button
            type="button"
            className="icon-button"
            aria-label={t("linked.zoomOut")}
            disabled={zoom <= 60}
            onClick={() => setZoom(zoom - 20)}
          >
            <Minus size={16} />
          </button>
          <button
            type="button"
            className="icon-button linked-zoom"
            aria-label={t("linked.zoomReset")}
            onClick={() => setZoom(100)}
          >
            {zoom}%
          </button>
          <button
            type="button"
            className="icon-button"
            aria-label={t("linked.zoomIn")}
            disabled={zoom >= 180}
            onClick={() => setZoom(zoom + 20)}
          >
            <Plus size={16} />
          </button>
          <button
            type="button"
            className="icon-button"
            aria-label={t("linked.locate")}
            title={t("linked.locate")}
            disabled={
              active === undefined || !state.nodes.some((n) => n.id === active)
            }
            onClick={() => follow(active)}
          >
            <LocateFixed size={17} />
          </button>
        </div>
      </div>
      <div className="linked-endpoints">
        {(["first", "last"] as const).map((end) => (
          <button
            key={end}
            type="button"
            className="secondary-button"
            disabled={state[end] === null}
            onClick={() => follow(state[end] ?? undefined)}
          >
            <code>
              {end} → {state[end] === null ? "null" : `#${state[end]}`}
            </code>
          </button>
        ))}
      </div>
      <div
        ref={scroller}
        className="linked-scroll"
        tabIndex={0}
        role="region"
        aria-label={t("linked.chain")}
      >
        {state.nodes.length === 0 && (
          <p className="linked-empty">{t("linked.empty")}</p>
        )}
        <div className="linked-chain" style={{ zoom: zoom / 100 }}>
          <AnimatePresence initial={false} mode="popLayout">
            {state.nodes.map((node, index) => {
              const old = oldNodes?.get(node.id);
              const successor = state.nodes[index + 1];
              const linksChanged =
                oldNodes &&
                (!old ||
                  old.next !== node.next ||
                  (successor &&
                    oldNodes.get(successor.id)?.prev !== successor.prev));
              const label = elementLabel(node.element);
              const replaced =
                step?.event === "LINKED_REPLACED" && route.active === node.id;
              return (
                <motion.div
                  key={node.id}
                  className="linked-unit"
                  layout={reduced ? false : "position"}
                  layoutDependency={state.nodes}
                  initial={reduced ? false : { opacity: 0 }}
                  animate={{ opacity: 1 }}
                  exit={{ opacity: reduced ? 1 : 0 }}
                  transition={{ duration: reduced ? 0 : 0.18 }}
                >
                  <div className="linked-card">
                    <div className="linked-anchor">
                      {state.first === node.id && <code>{"first ↓"}</code>}
                      {state.last === node.id && <code>{"last ↓"}</code>}
                    </div>
                    <button
                      type="button"
                      className={`array-cell linked-node ${route.visited.has(node.id) ? "visited" : ""} ${route.active === node.id ? "highlighted" : ""}`}
                      aria-pressed={selected === node.id}
                      aria-label={t("linked.nodeLabel", {
                        id: node.id,
                        index,
                        value: label,
                      })}
                      data-linked-id={node.id}
                      onClick={() =>
                        onSelect(
                          selected === node.id ? undefined : selection(node.id),
                        )
                      }
                    >
                      <small>
                        [{index}] <span>#{node.id}</span>
                      </small>
                      <strong
                        className={replaced ? "linked-replaced" : undefined}
                        key={label}
                      >
                        {label}
                      </strong>
                      <small>{node.element.type}</small>
                    </button>
                    <div className="linked-null">
                      {node.prev === null && (
                        <code
                          className={
                            route.hops.has(`${node.id}:prev:null`)
                              ? "followed"
                              : undefined
                          }
                        >
                          {"prev → null"}
                        </code>
                      )}
                      {node.next === null && (
                        <code
                          className={
                            route.hops.has(`${node.id}:next:null`)
                              ? "followed"
                              : undefined
                          }
                        >
                          {"next → null"}
                        </code>
                      )}
                    </div>
                  </div>
                  {successor && (
                    <div
                      className={`linked-arrows ${linksChanged ? "linked-changed" : ""}`}
                      key={`${node.next}:${successor.prev}`}
                    >
                      <span
                        className={
                          route.hops.has(`${node.id}:next:${node.next}`)
                            ? "followed"
                            : undefined
                        }
                      >
                        {"next"} <b aria-hidden="true">⟶</b>
                      </span>
                      <span
                        className={
                          route.hops.has(
                            `${successor.id}:prev:${successor.prev}`,
                          )
                            ? "followed"
                            : undefined
                        }
                      >
                        <b aria-hidden="true">⟵</b> {"prev"}
                      </span>
                    </div>
                  )}
                </motion.div>
              );
            })}
          </AnimatePresence>
        </div>
      </div>
    </section>
  );
}
