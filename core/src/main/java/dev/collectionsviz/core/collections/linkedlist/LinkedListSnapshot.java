// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.command.Element;

import java.util.List;

public record LinkedListSnapshot(String collection, String phase, int size, Long first, Long last,
                                 List<Node> nodes) implements Snapshot {
    public static final int SCHEMA_VERSION = 1;

    public LinkedListSnapshot {
        nodes = List.copyOf(nodes);
    }

    /** LinkedList has no backing buffer. This is not a wire field. */
    @Override
    public int capacity() {
        return 0;
    }

    public record Node(long id, Element element, Long prev, Long next) {
    }
}
