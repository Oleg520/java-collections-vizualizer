import { useEffect, useReducer } from "react";
import type { Trace } from "../api/types/index";

export type PlaybackNavigation = "seek" | "step" | "play";

interface PlaybackState {
  trace?: Trace;
  cursor: number;
  playing: boolean;
  navigation: PlaybackNavigation;
  speed: number;
}

type PlaybackAction =
  | { type: "reset" | "pause" | "toggle" }
  | { type: "accept"; trace: Trace }
  | { type: "navigate"; cursor: number; navigation: PlaybackNavigation }
  | { type: "speed"; speed: number }
  | { type: "tick"; scheduled: PlaybackState };

export const initialPlayback: PlaybackState = {
  cursor: 0,
  playing: false,
  navigation: "seek",
  speed: 1,
};

export function updatePlayback(
  state: PlaybackState,
  action: PlaybackAction,
): PlaybackState {
  const end = (state.trace?.steps.length ?? 1) - 1;
  switch (action.type) {
    case "reset":
      return { ...initialPlayback, speed: state.speed };
    case "accept":
      return {
        ...initialPlayback,
        speed: state.speed,
        trace: action.trace,
        playing: action.trace.steps.length > 1,
      };
    case "pause":
      return state.playing ? { ...state, playing: false } : state;
    case "navigate":
      return {
        ...state,
        cursor: Math.max(0, Math.min(action.cursor, end)),
        playing: false,
        navigation: action.navigation,
      };
    case "toggle":
      if (end <= 0) return state;
      return state.cursor === end
        ? { ...state, cursor: 0, playing: true, navigation: "seek" }
        : { ...state, playing: !state.playing };
    case "speed":
      return { ...state, speed: action.speed };
    case "tick": {
      // A queued timer can only advance the playback state that scheduled it.
      if (state !== action.scheduled || !state.playing) return state;
      const cursor = state.cursor + 1;
      return { ...state, cursor, playing: cursor < end, navigation: "play" };
    }
  }
}

/** Owns the latest trace and local playback; navigation never calls the API. */
export function useTracePlayback() {
  const [state, dispatch] = useReducer(updatePlayback, initialPlayback);

  useEffect(() => {
    if (!state.playing) return;
    const timer = setTimeout(() => {
      dispatch({ type: "tick", scheduled: state });
    }, 1000 / state.speed);
    return () => clearTimeout(timer);
  }, [state]);

  return {
    ...state,
    step: state.trace?.steps[state.cursor],
    setSpeed: (speed: number) => dispatch({ type: "speed", speed }),
    pause: () => dispatch({ type: "pause" }),
    reset: () => dispatch({ type: "reset" }),
    accept: (trace: Trace) => dispatch({ type: "accept", trace }),
    navigate: (cursor: number, navigation: PlaybackNavigation = "seek") =>
      dispatch({ type: "navigate", cursor, navigation }),
    togglePlay: () => dispatch({ type: "toggle" }),
  };
}
