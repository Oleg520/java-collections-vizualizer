// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.protocol.command;

public record Operation(OperationType type, KeySpec key, String value, Integer index, Element element,
                        Integer minCapacity) {
    public Operation(OperationType type, KeySpec key, String value) {
        this(type, key, value, null, null, null);
    }

    public static Operation array(OperationType type, Integer index, Element element, Integer minCapacity) {
        return new Operation(type, null, null, index, element, minCapacity);
    }
}
