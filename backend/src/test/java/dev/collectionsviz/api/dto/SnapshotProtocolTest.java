package dev.collectionsviz.api.dto;

import dev.collectionsviz.api.error.ApiException;
import dev.collectionsviz.core.protocol.CollectionType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SnapshotProtocolTest {
    @Test
    void unspecifiedIsNotAHashMapLegacyProtocol() {
        assertEquals(0, SnapshotProtocol.UNSPECIFIED);
        assertEquals("0", SnapshotProtocol.DEFAULT_REQUEST_VERSION);
        assertEquals(2, SnapshotProtocol.schemaVersion(CollectionType.HASH_MAP));
        assertEquals(1, SnapshotProtocol.schemaVersion(CollectionType.ARRAY_LIST));
        assertEquals(3, SnapshotProtocol.schemaVersion(CollectionType.LINKED_LIST));
        for (int version : new int[]{Integer.MIN_VALUE, -1, 0, 1, 2, 3, Integer.MAX_VALUE}) {
            for (var collection : CollectionType.values()) {
                boolean accepted = switch (collection) {
                    case HASH_MAP -> version == 2;
                    case ARRAY_LIST -> version == 0 || version == 1 || version == 2;
                    case LINKED_LIST -> version == 0 || version == 3;
                };
                if (accepted) assertDoesNotThrow(() -> SnapshotProtocol.require(version, collection.name()));
                else {
                    var error = assertThrows(ApiException.class,
                            () -> SnapshotProtocol.require(version, collection.name()));
                    assertEquals(426, error.status);
                    assertEquals("API_VERSION_MISMATCH", error.code);
                }
            }
        }
    }

    @Test void resetNegotiatesLinkedListTransitionsAndPreservesLegacySourceChecks() {
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(3, CollectionType.HASH_MAP, CollectionType.LINKED_LIST));
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(3, CollectionType.ARRAY_LIST, CollectionType.LINKED_LIST));
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(2, CollectionType.LINKED_LIST, CollectionType.HASH_MAP));
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(2, CollectionType.LINKED_LIST, CollectionType.ARRAY_LIST));
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(2, CollectionType.HASH_MAP, CollectionType.ARRAY_LIST));
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(1, CollectionType.ARRAY_LIST, CollectionType.ARRAY_LIST));
        assertDoesNotThrow(() -> SnapshotProtocol.requireReset(0, CollectionType.ARRAY_LIST, CollectionType.ARRAY_LIST));
        assertThrows(ApiException.class, () -> SnapshotProtocol.requireReset(1, CollectionType.HASH_MAP, CollectionType.ARRAY_LIST));
        assertThrows(ApiException.class, () -> SnapshotProtocol.requireReset(1, CollectionType.HASH_MAP, CollectionType.LINKED_LIST));
    }
}
