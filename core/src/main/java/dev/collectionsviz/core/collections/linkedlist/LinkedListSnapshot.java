package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.Snapshot;
import java.util.List;

public record LinkedListSnapshot(String collection, String phase, int size, int capacity,
                                 Long firstId, Long lastId, List<LinkedNode> nodes) implements Snapshot {
    public static final int SCHEMA_VERSION = 3;
    public LinkedListSnapshot { nodes = List.copyOf(nodes); }
}
