// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.protocol;

import dev.collectionsviz.core.protocol.command.Operation;

import java.util.Map;

public record Step<S>(int index, Operation operation, String event, String stage,
                      String message, Map<String, Object> details, S snapshot) {
}
