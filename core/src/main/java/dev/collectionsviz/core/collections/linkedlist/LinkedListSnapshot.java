package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.command.Element;

import java.util.List;

public record LinkedListSnapshot(String collection, String phase, int size, Long first, Long last,
                                 List<NodeView> nodes) implements Snapshot {
    public static final int SCHEMA_VERSION = 1;

    /** Number of allocated array slots. LinkedList has no backing array or wire capacity field. */
    @Override
    public int capacity() {
        return 0;
    }

    public record NodeView(long id, Element item, Long prev, Long next) {
    }
}
