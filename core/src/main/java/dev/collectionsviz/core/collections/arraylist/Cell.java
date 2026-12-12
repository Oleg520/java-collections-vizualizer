// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.collections.arraylist;

import dev.collectionsviz.core.protocol.command.Element;

/**
 * IDs identify teaching occurrences, never Java object addresses.
 */
public record Cell(long id, Element element) {
}
