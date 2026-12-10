package dev.collectionsviz.api.trace.linkedlist;

import dev.collectionsviz.api.dto.CompactTraceResponse;
import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedNode;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import java.util.*;

/** Pools node versions and frames for compact LinkedList traces. */
public record CompactLinkedTrace(int schemaVersion, UUID sessionId, long revision, String encoding,
                                 Trace<Integer> trace, List<Frame> framePool, List<LinkedNode> nodePool)
        implements CompactTraceResponse {
    public record Frame(String collection, String phase, int size, int capacity, Long firstId, Long lastId,
                        List<Integer> nodes) { }

    public static CompactLinkedTrace encode(SessionTrace<LinkedListSnapshot> response) {
        var encoder = new Encoder();
        var source = response.trace();
        int before = encoder.frame(source.before());
        var steps = source.steps().stream().map(s -> new Step<>(s.index(), s.operation(), s.event(), s.stage(),
                s.message(), s.details(), encoder.frame(s.snapshot()))).toList();
        var trace = new Trace<>(LinkedListSnapshot.SCHEMA_VERSION, "LINKED_LIST", source.operation(), source.result(),
                before, steps, encoder.frame(source.committed()));
        return new CompactLinkedTrace(LinkedListSnapshot.SCHEMA_VERSION, response.sessionId(), response.revision(),
                "linked-nodes-v1", trace, List.copyOf(encoder.frames), List.copyOf(encoder.nodes));
    }

    private static final class Encoder {
        final Map<LinkedNode, Integer> nodeIndices = new LinkedHashMap<>();
        final List<LinkedNode> nodes = new ArrayList<>();
        final Map<Frame, Integer> frameIndices = new LinkedHashMap<>();
        final List<Frame> frames = new ArrayList<>();

        int frame(LinkedListSnapshot snapshot) {
            var refs = new ArrayList<Integer>();
            for (var node : snapshot.nodes()) refs.add(nodeIndices.computeIfAbsent(node, n -> {
                nodes.add(n); return nodes.size() - 1;
            }));
            var frame = new Frame(snapshot.collection(), snapshot.phase(), snapshot.size(), snapshot.capacity(),
                    snapshot.firstId(), snapshot.lastId(), List.copyOf(refs));
            return frameIndices.computeIfAbsent(frame, f -> { frames.add(f); return frames.size() - 1; });
        }
    }
}
