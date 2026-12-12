// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.collections.arraylist;

import java.util.List;

public record Buffer(long id, int capacity, List<Cell> cells) {
}
