// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.api.dto;

import dev.collectionsviz.core.protocol.Trace;

/**
 * Common metadata for compact response observation.
 */
public interface CompactTraceResponse {
    Trace<?> trace();
}
