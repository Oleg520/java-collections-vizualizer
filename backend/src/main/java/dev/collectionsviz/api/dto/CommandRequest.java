// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.api.dto;

import dev.collectionsviz.core.protocol.command.Operation;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CommandRequest(@NotNull @PositiveOrZero Long expectedRevision, @NotNull Operation operation) {
}
