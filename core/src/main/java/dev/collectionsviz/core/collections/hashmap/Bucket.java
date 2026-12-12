// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.collections.hashmap;

import java.util.List;

/**
 * Occupied buckets and temporary areas. headId/rootId address physical objectId, possibly in another area.
 */
public record Bucket(int index, String kind, long headId, Long rootId, List<NodeView> nodes) {
}
