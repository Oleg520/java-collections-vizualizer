import { useEffect, useState } from "react";
import type { Trace } from "../api/types/index";
import { appendTrace, clampTraceCursor, nextHistoryIndex } from "./history";

export type PlaybackNavigation = "seek" | "step" | "play";

/** Owns immutable operation history and local playback; navigation never calls the API. */
export function useTracePlayback() {
  const [history, setHistory] = useState<Trace[]>([]);
  const [historyIndex, setHistoryIndex] = useState(-1);
  const [cursor, setCursor] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [navigation, setNavigation] = useState<PlaybackNavigation>("seek");
  const [speed, setSpeed] = useState(1);
  const trace = history[historyIndex];
  const step = trace?.steps[cursor];

  useEffect(() => {
    if (!playing || !trace) return;
    if (cursor >= trace.steps.length - 1) {
      setPlaying(false);
      return;
    }
    const timer = setTimeout(() => {
      setNavigation("play");
      setCursor((n) => clampTraceCursor(n + 1, trace));
    }, 1000 / speed);
    return () => clearTimeout(timer);
  }, [playing, trace, cursor, speed]);

  const pause = () => setPlaying(false);
  const showCommitted = () => {
    setNavigation("seek");
    setHistoryIndex(-1);
    setCursor(0);
  };
  const reset = () => {
    setHistory([]);
    showCommitted();
  };
  const accept = (next: Trace) => {
    setNavigation("seek");
    setHistory((prev) => appendTrace(prev, next));
    setHistoryIndex(nextHistoryIndex(history.length));
    setCursor(0);
    setPlaying(true);
  };
  const navigate = (index: number, reason: PlaybackNavigation = "seek") => {
    setNavigation(reason);
    setPlaying(false);
    setCursor(clampTraceCursor(index, trace));
  };
  const togglePlay = () => {
    if (!trace) return;
    if (cursor === trace.steps.length - 1) {
      setNavigation("seek");
      setCursor(0);
    }
    setPlaying((p) => !p);
  };
  const selectHistory = (index: number) => {
    setNavigation("seek");
    setHistoryIndex(index);
    setCursor(0);
    setPlaying(false);
  };

  return {
    history,
    historyIndex,
    cursor,
    playing,
    speed,
    navigation,
    setSpeed,
    trace,
    step,
    pause,
    reset,
    accept,
    showCommitted,
    navigate,
    togglePlay,
    selectHistory,
  };
}
