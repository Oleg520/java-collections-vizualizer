import type { DisplayError, Message } from "../i18n/errors";
import type { MessageKey } from "../i18n/catalog";
import { useEffect, useRef, useState } from "react";
import { api, ApiError } from "../api/api";
import { SessionConnection } from "./sessionConnection";
import type {
  CollectionType,
  Operation,
  Scenario,
  Session,
  SessionTrace,
  Trace,
} from "../api/types/index";

interface PlaybackActions {
  pause: () => void;
  reset: () => void;
  accept: (trace: Trace) => void;
}

/** Owns committed Java state and serializes requests, including explicit session recovery. */
export function useJavaSession(playback: PlaybackActions) {
  const [session, setSession] = useState<Session | null>(null);
  const [lastKnownSession, setLastKnownSession] = useState<Session | null>(
    null,
  );
  const [retryAt, setRetryAt] = useState(0);
  const [now, setNow] = useState(Date.now());
  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [busy, setBusy] = useState(false);
  const [slow, setSlow] = useState(false);
  const [error, setError] = useState<DisplayError | null>(null);
  const busyRef = useRef(false);
  const epoch = useRef(0);
  const connection = useRef(new SessionConnection());
  const config = useRef<{ collection: CollectionType; capacity?: number }>({
    collection: "HASH_MAP",
  });
  const [collection, setCollection] = useState<CollectionType>("HASH_MAP");

  const reportError = (e: unknown) => {
    if (e instanceof ApiError)
      connection.current.retryAt = Math.max(
        connection.current.retryAt,
        e.retryAt,
      );
    setError({
      cause: e,
      expired: !!session && !connection.current.session,
      refresh: connection.current.needsRefresh,
    });
  };

  const publish = (current: Session, capacity?: number) => {
    const actual = current.collection as CollectionType;
    config.current = { collection: actual, capacity };
    setCollection(actual);
    setSession(current);
  };

  const loadScenarios = async (actual: CollectionType, generation: number) => {
    const demos = await api.scenarios(actual);
    if (generation === epoch.current) setScenarios(demos);
  };

  const startSession = async (
    next = config.current.collection,
    capacity: number | null | undefined = next === config.current.collection
      ? config.current.capacity
      : undefined,
  ) => {
    if (Date.now() < connection.current.retryAt) return;
    const previousConfig = config.current;
    const previous = connection.current.session;
    const changedCollection = next !== previousConfig.collection;
    const generation = ++epoch.current;
    config.current = { collection: next, capacity: capacity ?? undefined };
    setCollection(next);
    if (changedCollection) {
      setSession(null);
      setScenarios([]);
    }
    busyRef.current = true;
    setBusy(true);
    setError(null);
    playback.reset();
    try {
      const current = await connection.current.change(
        next,
        capacity ?? undefined,
        () => generation === epoch.current,
      );
      if (generation !== epoch.current || !current) return;
      publish(current, capacity ?? undefined);
      await loadScenarios(next, generation);
    } catch (e) {
      if (generation !== epoch.current) return;
      reportError(e);
      const current = connection.current.session;
      if (current && !connection.current.needsRefresh) {
        const actual = current.collection as CollectionType;
        const keptCapacity =
          current.id === previous?.id &&
          current.revision === previous.revision &&
          actual === previousConfig.collection
            ? previousConfig.capacity
            : actual === next
              ? (capacity ?? undefined)
              : undefined;
        publish(current, keptCapacity);
        if (changedCollection) {
          // A catalog failure must not discard a reconciled UUID or revision.
          await loadScenarios(actual, generation).catch(() => undefined);
        }
      } else {
        setSession(current?.collection === next ? current : null);
      }
    } finally {
      if (generation === epoch.current) {
        setRetryAt(connection.current.retryAt);
        busyRef.current = false;
        setBusy(false);
      }
    }
  };

  useEffect(() => {
    void startSession();
    return () => {
      epoch.current++;
    };
  }, []);
  useEffect(() => {
    if (session) setLastKnownSession(session);
  }, [session]);
  useEffect(() => {
    const currentTime = Date.now();
    setNow(currentTime);
    if (retryAt <= currentTime) return;
    const timer = setInterval(() => setNow(Date.now()), 250);
    return () => clearInterval(timer);
  }, [retryAt, retryAt > now]);
  useEffect(() => {
    if (!busy) {
      setSlow(false);
      return;
    }
    const timeout = setTimeout(() => setSlow(true), 3000);
    return () => clearTimeout(timeout);
  }, [busy]);

  const execute = async (
    work: (connection: SessionConnection) => Promise<SessionTrace>,
  ) => {
    if (
      busyRef.current ||
      !session ||
      connection.current.needsRefresh ||
      Date.now() < connection.current.retryAt
    )
      return;
    const generation = epoch.current;
    busyRef.current = true;
    setBusy(true);
    setError(null);
    playback.pause();
    try {
      const response = await work(connection.current);
      if (generation !== epoch.current) return;
      setSession(connection.current.session);
      playback.accept(response.trace);
    } catch (e) {
      if (generation !== epoch.current) return;
      reportError(e);
      const current = connection.current.session;
      setSession(current);
      if (current && current.collection !== config.current.collection) {
        const actual = current.collection as CollectionType;
        publish(current);
        setScenarios([]);
        await loadScenarios(actual, generation).catch(() => undefined);
      }
      // A definite rejection keeps the same session object. Reconciliation replaces it.
      if (current !== session || connection.current.needsRefresh)
        playback.reset();
    } finally {
      if (generation === epoch.current) {
        setRetryAt(connection.current.retryAt);
        busyRef.current = false;
        setBusy(false);
      }
    }
  };
  const command = (operation: Operation) => {
    if (session)
      void execute((conn) =>
        conn.execute((current) => api.command(current, operation)),
      );
  };
  const demo = (name: string) => {
    if (!session) return;
    void execute((conn) =>
      conn.execute((current) => api.scenario(current, name)),
    );
  };

  const recoverSession = async () => {
    if (busyRef.current || Date.now() < connection.current.retryAt) return;
    // A known UUID can be reconciled with a read even if reset changed its collection.
    if (!connection.current.session) {
      await startSession();
      return;
    }
    const generation = epoch.current;
    busyRef.current = true;
    setBusy(true);
    setError(null);
    playback.reset();
    try {
      const current = await connection.current.refresh();
      if (generation !== epoch.current) return;
      if (!current) {
        setSession(null);
        return;
      }
      const actual = current.collection as CollectionType;
      const sameCollection = actual === config.current.collection;
      publish(current, sameCollection ? config.current.capacity : undefined);
      if (!sameCollection) setScenarios([]);
      await loadScenarios(actual, generation);
    } catch (e) {
      if (generation !== epoch.current) return;
      setSession(
        connection.current.session?.collection === config.current.collection
          ? connection.current.session
          : null,
      );
      reportError(e);
    } finally {
      if (generation === epoch.current) {
        setRetryAt(connection.current.retryAt);
        busyRef.current = false;
        setBusy(false);
      }
    }
  };

  return {
    collection,
    lastKnownSession,
    recoverSession,
    recoveryLabel: (!connection.current.session
      ? "recovery.create"
      : connection.current.needsRefresh
        ? "recovery.reconnect"
        : "recovery.refresh") as MessageKey,
    retrySeconds: Math.max(0, Math.ceil((retryAt - now) / 1000)),
    uncertain: connection.current.needsRefresh,
    blocked: connection.current.needsRefresh || now < retryAt,
    switchCollection: (next: CollectionType) => void startSession(next, null),
    session,
    scenarios,
    busy,
    slow,
    error,
    setError: (value: Message | null) => setError(value),
    startSession,
    command,
    demo,
  };
}
