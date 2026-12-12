// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.scenario;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.command.Operation;

import java.util.List;

/** A validated sequence of Java commands. Null capacity selects the default constructor. */
public record ScenarioDefinition(CollectionType collection, String id, Integer initialCapacity,
                                 List<Operation> operations) {
    public static final int MAX_OPERATIONS = 64;

    public ScenarioDefinition {
        operations = List.copyOf(operations);
        if (operations.isEmpty() || operations.size() > MAX_OPERATIONS)
            throw new IllegalArgumentException("operations must contain 1.." + MAX_OPERATIONS + " commands");
    }
}
