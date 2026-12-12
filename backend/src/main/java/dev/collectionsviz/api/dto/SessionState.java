// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.api.dto;

import dev.collectionsviz.core.protocol.Snapshot;

import java.util.UUID;

public record SessionState(int schemaVersion, UUID id, String collection, long revision, long expiresInSeconds,
                           Snapshot state) {
}
