// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.protocol;

public interface Snapshot {
    String phase();

    int size();

    int capacity();
}
