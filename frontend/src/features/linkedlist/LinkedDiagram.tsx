import { useId, useLayoutEffect, useMemo, useRef, useState } from "react";
import { Minus, Plus, LocateFixed } from "lucide-react";
import type { LinkedSnapshot, Step, Trace } from "../../api/types";
import { useI18n } from "../../i18n/LocaleProvider";
import type { PlaybackNavigation } from "../../playback/useTracePlayback";
import { elementLabel } from "../arraylist/presentation";
import {
  canAnimateTransition,
  transitionDuration,
} from "../hashmap/transitions";
import { focusedNode, selection, type NodeSelection } from "./presentation";
import {
  allocationOpacity,
  canvasHeight,
  card,
  endpoints,
  endpointTargets,
  linksFor,
  nodePlacements,
  nullMarker,
  pointerPosition,
  positionsFor,
  referenceRoute,
  rowY,
  traceOperations,
  type NodePosition,
} from "./layout";

const toneNames = ["normal", "followed", "added", "removed"] as const;

export function LinkedDiagram({
  state,
  step,
  trace,
  cursor = -1,
  speed = 1,
  playing,
  navigation = "seek",
  selectedId,
  onSelect,
}: {
  state: LinkedSnapshot;
  step?: Step;
  trace?: Trace;
  cursor?: number;
  speed?: number;
  playing?: boolean;
  navigation?: PlaybackNavigation;
  selectedId?: NodeSelection;
  onSelect: (id: NodeSelection | undefined) => void;
}) {
  const { t } = useI18n();
  const marker = useId();
  const scroller = useRef<HTMLDivElement>(null);
  const canvas = useRef<HTMLDivElement>(null);
  const previous = useRef<{
    trace?: Trace;
    cursor: number;
    view: string;
    positions: Map<number, NodePosition>;
  }>(undefined);
  const interrupted = useRef(false);
  const [zoom, setZoom] = useState(100);
  const operations = useMemo(() => traceOperations(trace), [trace]);
  const operation = operations?.[cursor];
  const {
    positions,
    width,
    nodes: orderedNodes,
  } = useMemo(() => positionsFor(state, operation), [state, operation]);
  const placements = useMemo(
    () => nodePlacements(state, operation),
    [state, operation],
  );
  const links = useMemo(() => linksFor(state, step), [state, step]);
  const pointers = useMemo(() => endpointTargets(links), [links]);
  const focus = focusedNode(step, positions);
  const selected = selectedId?.logicalId;
  const active = focus ?? selected;
  const scale = zoom / 100;

  const follow = (id: number | undefined) => {
    const box = scroller.current;
    const point = id === undefined ? undefined : positions.get(id);
    if (!box || !point) return;
    const x = point.x * scale;
    const right = x + card.width * scale;
    if (x >= box.scrollLeft && right <= box.scrollLeft + box.clientWidth)
      return;
    box.scrollLeft = x + (card.width * scale) / 2 - box.clientWidth / 2;
  };

  useLayoutEffect(() => {
    if (!positions.size && scroller.current) scroller.current.scrollLeft = 0;
    else follow(focus);
  }, [focus, positions, scale]);
  useLayoutEffect(() => follow(selected), [selected]);

  useLayoutEffect(() => {
    const from = previous.current;
    const current = { trace, cursor, view: "linkedlist", positions };
    previous.current = current;
    const motion = window.matchMedia("(prefers-reduced-motion: reduce)");
    const wasInterrupted = interrupted.current;
    interrupted.current = false;
    if (
      !canvas.current ||
      !from ||
      !canAnimateTransition(
        from,
        current,
        navigation,
        motion.matches,
        wasInterrupted,
      )
    )
      return;
    const candidate = step?.details.nodeId;
    const openingId =
      step?.event === "LINKED_NODE_CREATED" &&
      cursor > from.cursor &&
      typeof candidate === "number" &&
      positions.has(candidate) &&
      !from.positions.has(candidate)
        ? candidate
        : undefined;
    const moving = new Map<number, NodePosition>();
    for (const [id, point] of positions) {
      const old = from.positions.get(id);
      if (!old) {
        if (id !== openingId) return;
      } else if (old.x !== point.x) {
        moving.set(id, old);
      }
    }
    if (!moving.size && openingId === undefined) return;

    const openingNode =
      openingId === undefined
        ? undefined
        : canvas.current.querySelector<HTMLElement>(
            `[data-linked-id="${openingId}"]`,
          );
    const openingPosition =
      openingId === undefined ? undefined : positions.get(openingId);
    const openingSlot = openingPosition?.slot;
    const successor =
      openingPosition &&
      [...positions.values()].find(
        (point) => point.slot === openingPosition.slot + 1,
      );
    const slotWidth =
      successor && openingPosition
        ? successor.x - openingPosition.x
        : undefined;
    openingNode?.style.setProperty("pointer-events", "none");
    const nodes = [...moving.keys()].map((id) => ({
      id,
      element: canvas.current?.querySelector<HTMLElement>(
        `[data-linked-id="${id}"]`,
      ),
    }));
    const isMoving = (id: number | null) => id !== null && moving.has(id);
    const isEndpointMoving = (field: "first" | "last") =>
      isMoving(pointers[field]);
    const paths = links.flatMap((link, index) => {
      const field = link.field;
      const owner = link.owner === null ? undefined : positions.get(link.owner);
      const target =
        link.target === null ? undefined : positions.get(link.target);
      const openingLink =
        openingId !== undefined &&
        (link.owner === openingId || link.target === openingId);
      const opensBypass =
        openingSlot !== undefined &&
        owner &&
        target &&
        Math.abs(owner.slot - target.slot) === 2 &&
        (owner.slot + target.slot) / 2 === openingSlot;
      if (
        !openingLink &&
        !isMoving(link.owner) &&
        !isMoving(link.target) &&
        !((field === "first" || field === "last") && isEndpointMoving(field))
      )
        return [];
      const path = canvas.current?.querySelector<SVGPathElement>(
        `[data-link-path="${index}"]`,
      );
      return [
        {
          link,
          path,
          reveal: openingLink ? path?.parentElement : undefined,
          opensBypass,
          terminal: canvas.current?.querySelector<SVGGElement>(
            `[data-link-null="${index}"]`,
          ),
        },
      ];
    });
    const labels = endpoints.filter(isEndpointMoving).map((field) => ({
      field,
      label: canvas.current?.querySelector<SVGGElement>(
        `[data-pointer-label="${field}"]`,
      ),
    }));
    let animation = 0;
    let running = true;
    const draw = (fraction: number) => {
      const eased = 1 - (1 - fraction) ** (openingNode ? 3 : 2);
      const opacity = allocationOpacity(eased, slotWidth);
      openingNode?.style.setProperty("opacity", String(opacity));
      if (opacity > 0) openingNode?.style.removeProperty("pointer-events");
      const coordinates = new Map(positions);
      for (const { id, element } of nodes) {
        const old = moving.get(id)!;
        const end = positions.get(id)!;
        const point = { slot: end.slot, x: old.x + (end.x - old.x) * eased };
        coordinates.set(id, point);
        element?.style.setProperty(
          "--linked-animated-position",
          `translate(${point.x}px, ${rowY}px)`,
        );
      }
      for (const { link, path, terminal, reveal, opensBypass } of paths) {
        reveal?.style.setProperty("opacity", String(opacity));
        const route = referenceRoute(
          link,
          coordinates,
          pointers,
          opensBypass ? eased : 1,
        );
        if (!route) continue;
        path?.style.setProperty("d", `path("${route.d}")`);
        if (route.terminal) {
          const { x, y } = route.terminal;
          terminal?.style.setProperty("transform", `translate(${x}px, ${y}px)`);
        }
      }
      for (const { field, label } of labels) {
        const { x, y } = pointerPosition(field, coordinates, pointers);
        label?.style.setProperty("transform", `translate(${x}px, ${y}px)`);
      }
    };
    const settle = () => {
      cancelAnimationFrame(animation);
      running = false;
      for (const { element } of nodes)
        element?.style.removeProperty("--linked-animated-position");
      openingNode?.style.removeProperty("opacity");
      openingNode?.style.removeProperty("pointer-events");
      for (const { path, terminal, reveal } of paths) {
        reveal?.style.removeProperty("opacity");
        path?.style.removeProperty("d");
        terminal?.style.removeProperty("transform");
      }
      for (const { label } of labels) label?.style.removeProperty("transform");
    };
    const duration = openingNode
      ? Math.min(0.42, 0.7 / speed)
      : transitionDuration(speed);
    const start = performance.now();
    const tick = (now: number) => {
      const fraction = Math.min(1, (now - start) / (1000 * duration));
      if (fraction === 1) {
        settle();
        return;
      }
      draw(fraction);
      animation = requestAnimationFrame(tick);
    };
    draw(0);
    animation = requestAnimationFrame(tick);
    motion.addEventListener("change", settle);
    return () => {
      interrupted.current = running;
      settle();
      motion.removeEventListener("change", settle);
    };
  }, [
    positions,
    links,
    pointers,
    step,
    trace,
    cursor,
    navigation,
    speed,
    playing,
  ]);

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
            disabled={active === undefined || !positions.has(active)}
            onClick={() => follow(active)}
          >
            <LocateFixed size={17} />
          </button>
        </div>
      </div>
      <div
        ref={scroller}
        className="linked-scroll"
        tabIndex={0}
        role="region"
        aria-label={t("linked.chain")}
      >
        <div
          className="linked-extent"
          style={{ width: width * scale, height: canvasHeight * scale }}
        >
          <div
            ref={canvas}
            className="linked-canvas"
            style={{ width, height: canvasHeight, scale }}
          >
            <svg
              className="linked-links"
              width={width}
              height={canvasHeight}
              aria-hidden="true"
            >
              <defs>
                {toneNames.map((tone) => (
                  <marker
                    key={tone}
                    id={`${marker}-${tone}`}
                    markerWidth="7"
                    markerHeight="7"
                    refX="6"
                    refY="3"
                    orient="auto"
                    markerUnits="userSpaceOnUse"
                  >
                    <path
                      d="M 0 0 L 7 3 L 0 6 Z"
                      className={`linked-tip ${tone}`}
                    />
                  </marker>
                ))}
              </defs>
              {links.map((link, index) => {
                const route = referenceRoute(link, positions, pointers);
                if (!route) return null;
                return (
                  <g
                    key={`${link.field}:${link.owner}:${link.tone === "removed" ? "old" : "current"}`}
                    className={`linked-edge ${link.tone}`}
                    data-field={link.field}
                    data-owner={link.owner}
                    data-target={link.target ?? "null"}
                  >
                    <path
                      d={route.d}
                      data-link-path={index}
                      markerEnd={
                        route.terminal
                          ? undefined
                          : `url(#${marker}-${link.tone})`
                      }
                    />
                    {route.terminal && (
                      <g
                        className="linked-null"
                        data-link-null={index}
                        transform={`translate(${route.terminal.x} ${route.terminal.y})`}
                      >
                        <rect
                          x={-nullMarker.width / 2}
                          y={-nullMarker.height / 2}
                          width={nullMarker.width}
                          height={nullMarker.height}
                          rx="4"
                        />
                        <text textAnchor="middle" dominantBaseline="central">
                          null
                        </text>
                      </g>
                    )}
                  </g>
                );
              })}
              {endpoints.map((field) => {
                const point = pointerPosition(field, positions, pointers);
                const tone = links.find(
                  (link) => link.field === field && link.tone !== "removed",
                )?.tone;
                return (
                  <g
                    key={field}
                    data-pointer-label={field}
                    className={`linked-pointer ${tone}`}
                    transform={`translate(${point.x} ${point.y})`}
                  >
                    <rect x="-20" y="-9" width="40" height="18" rx="5" />
                    <text textAnchor="middle" dominantBaseline="central">
                      {field}
                    </text>
                  </g>
                );
              })}
            </svg>
            <span className="sr-only">
              {endpoints
                .map(
                  (field) =>
                    `${field} → ${state[field] === null ? "null" : `#${state[field]}`}`,
                )
                .join(", ")}
            </span>
            {state.nodes.length === 0 && (
              <p className="linked-empty" style={{ top: rowY }}>
                {t("linked.empty")}
              </p>
            )}
            {orderedNodes.map((node, index) => {
              const point = positions.get(node.id)!;
              const label = elementLabel(node.element);
              const committed = state.phase === "COMMITTED";
              const placement = placements.get(node.id);
              const itemWrite =
                step?.event === "LINKED_ITEM_WRITTEN" &&
                step.details.nodeId === node.id;
              return (
                <button
                  key={node.id}
                  type="button"
                  className={`array-cell linked-node ${placement} ${focus === node.id ? "highlighted" : ""} ${itemWrite ? "item-written" : ""}`}
                  aria-pressed={selected === node.id}
                  aria-label={
                    committed
                      ? t("linked.nodeLabel", {
                          id: node.id,
                          index,
                          value: label,
                        })
                      : t(
                          placement === "detached"
                            ? "linked.detachedNodeLabel"
                            : placement === "staged"
                              ? "linked.stagedNodeLabel"
                              : "linked.physicalNodeLabel",
                          { id: node.id, value: label },
                        )
                  }
                  data-linked-id={node.id}
                  style={
                    {
                      "--linked-position": `translate(${point.x}px, ${rowY}px)`,
                    } as React.CSSProperties
                  }
                  onClick={() =>
                    onSelect(
                      selected === node.id ? undefined : selection(node.id),
                    )
                  }
                >
                  <small>
                    {committed ? `[${index}] ` : ""}#{node.id}
                  </small>
                  <strong title={label}>{label}</strong>
                  <small>{node.element.type}</small>
                </button>
              );
            })}
          </div>
        </div>
      </div>
    </section>
  );
}
