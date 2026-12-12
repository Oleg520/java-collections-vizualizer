// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.engine;

import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Operation;

/**
 * A new collection supplies its state type and reuses commands and trace playback.
 */
public interface CollectionEngine<S> {
    S snapshot();

    Trace<S> execute(Operation operation);

    /** A scenario RESET uses its own constructor while preserving the session constructor. */
    Trace<S> resetForScenario(Integer capacity);
}
