package dev.collectionsviz.core.scenario;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.command.Operation;

import java.util.List;

/** A validated sequence of Java commands. Null capacity selects the default constructor. */
public record ScenarioDefinition(CollectionType collection, String id, Integer initialCapacity,
                                 List<Operation> operations, boolean captureSetup) {
    public ScenarioDefinition {
        operations = List.copyOf(operations);
        if (operations.isEmpty()) throw new IllegalArgumentException("A scenario needs an operation");
    }
}
