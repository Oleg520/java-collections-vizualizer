package dev.collectionsviz.api.dto;

import dev.collectionsviz.api.error.ApiException;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;
import dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.protocol.CollectionType;

/**
 * Required on HashMap writes/reads. Old open tabs must reload before any mutation.
 */
public final class SnapshotProtocol {
    /**
     * Missing/empty query parameter: no protocol negotiated, never a HashMap legacy mode.
     */
    public static final int UNSPECIFIED = 0;
    public static final String DEFAULT_REQUEST_VERSION = "" + UNSPECIFIED;

    private SnapshotProtocol() {
    }

    public static int schemaVersion(CollectionType collection) {
        return switch (collection) {
            case HASH_MAP -> HashMapSnapshot.SCHEMA_VERSION;
            case ARRAY_LIST -> ArrayListSnapshot.SCHEMA_VERSION;
            case LINKED_LIST -> LinkedListSnapshot.SCHEMA_VERSION;
        };
    }

    public static void require(int version, String collection) {
        boolean hashMap = collection.equals(CollectionType.HASH_MAP.name());
        boolean linkedList = collection.equals(CollectionType.LINKED_LIST.name());
        boolean compatible = hashMap ? version == HashMapSnapshot.SCHEMA_VERSION
                : linkedList ? version == UNSPECIFIED || version == LinkedListSnapshot.SCHEMA_VERSION
                : version == UNSPECIFIED || version == ArrayListSnapshot.SCHEMA_VERSION || version == HashMapSnapshot.SCHEMA_VERSION;
        if (!compatible)
            throw new ApiException(426, "API_VERSION_MISMATCH",
                    "Версия HashMap API несовместима. Обновите страницу после обновления backend. Команда не выполнена.");
    }

    /** A reset uses the source protocol for existing collections and the target protocol for LinkedList switches. */
    public static void requireReset(int version, CollectionType current, CollectionType target) {
        require(version, target.name());
        if (current == CollectionType.LINKED_LIST || target == CollectionType.LINKED_LIST)
            return;
        require(version, current.name());
    }
}
