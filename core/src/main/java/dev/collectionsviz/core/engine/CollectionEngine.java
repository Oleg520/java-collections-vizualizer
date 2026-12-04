package dev.collectionsviz.core.engine;

import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Operation;

/**
 * A new collection supplies its state type and reuses commands and trace playback.
 */
public interface CollectionEngine<S> {
    S snapshot();

    Trace<S> execute(Operation operation);

    void executeUnrecorded(Operation operation);

    /**
     * A scenario RESET uses its own constructor without changing the session constructor.
     * Returns a trace only when capture is enabled.
     */
    Trace<S> resetForScenario(Integer capacity, boolean capture);
}
