package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.command.Element;
import java.util.List;

/** A coherent view of the live chain; IDs identify physical nodes, not values. */
public record LinkedListSnapshot(String collection, String phase, int size, int capacity,
                                 Long first, Long last, List<Node> nodes) implements Snapshot {
    public static final int SCHEMA_VERSION = 1;

    public record Node(long id, Element element, Long prev, Long next) { }
}
