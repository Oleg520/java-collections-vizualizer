package dev.collectionsviz.api.trace.linkedlist;

import dev.collectionsviz.api.dto.CompactTraceResponse;
import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot.NodeView;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;

import java.util.*;

public record CompactLinkedTrace(int schemaVersion, UUID sessionId, long revision, String encoding,
                                 Trace<Frame> trace, List<NodeView> nodePool,
                                 List<List<Integer>> chains) implements CompactTraceResponse {
    public record Frame(String phase, int size, Long first, Long last, int chainRef) {
    }

    private static final class Encoder {
        final Map<NodeView, Integer> nodes = new LinkedHashMap<>();
        // Read-only steps share the engine's immutable node list.
        final Map<List<NodeView>, Integer> refs = new IdentityHashMap<>();
        final List<List<Integer>> chains = new ArrayList<>();

        Frame frame(LinkedListSnapshot s) {
            int ref = refs.computeIfAbsent(s.nodes(), chain -> {
                chains.add(chain.stream().map(n -> nodes.computeIfAbsent(n, ignored -> nodes.size())).toList());
                return chains.size() - 1;
            });
            return new Frame(s.phase(), s.size(), s.first(), s.last(), ref);
        }
    }

    public static CompactLinkedTrace encode(SessionTrace<LinkedListSnapshot> response) {
        var encoder = new Encoder();
        var source = response.trace();
        var before = encoder.frame(source.before());
        var steps = source.steps().stream().map(s -> new Step<>(s.index(), s.operation(), s.event(),
                s.stage(), s.message(), s.details(), encoder.frame(s.snapshot()))).toList();
        var trace = new Trace<>(source.schemaVersion(), source.collection(), source.operation(), source.result(),
                before, steps, encoder.frame(source.committed()));
        return new CompactLinkedTrace(source.schemaVersion(), response.sessionId(), response.revision(),
                "linked-frames-v1", trace, List.copyOf(encoder.nodes.keySet()), List.copyOf(encoder.chains));
    }
}
