// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.protocol;

import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.Result;

import java.util.List;

public record Trace<S>(int schemaVersion, String collection, Operation operation, Result result,
                       S before, List<Step<S>> steps, S committed) {
}
