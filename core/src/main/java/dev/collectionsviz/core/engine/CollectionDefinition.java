// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.engine;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.Snapshot;

import java.util.Objects;
import java.util.function.Function;

/**
 * Associates a collection's factory with its snapshot type.
 */
public record CollectionDefinition<S extends Snapshot>(CollectionType type, Class<S> snapshotType,
                                                       Function<Integer, CollectionEngine<S>> factory) {
    public CollectionDefinition {
        Objects.requireNonNull(type);
        Objects.requireNonNull(snapshotType);
        Objects.requireNonNull(factory);
    }

    public CollectionEngine<S> create(Integer capacity) {
        return factory.apply(capacity);
    }
}
