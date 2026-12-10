package dev.collectionsviz.api.trace.linkedlist;

import dev.collectionsviz.api.dto.CompactTraceResponse;
import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import java.util.*;

/** Node versions and chains are interned across frames. */
public record CompactLinkedTrace(int schemaVersion, UUID sessionId, long revision, String encoding,
                                Trace<Frame> trace, List<LinkedListSnapshot.Node> nodePool,
                                List<List<Integer>> chainPool) implements CompactTraceResponse {
    public record Frame(String collection, String phase, int size, int capacity, Long first, Long last, int chainRef) { }
    public static CompactLinkedTrace encode(SessionTrace<LinkedListSnapshot> response) {
        var encoder = new Encoder();
        var source = response.trace();
        var before = encoder.frame(source.before());
        var steps = source.steps().stream().map(s -> new Step<>(s.index(), s.operation(), s.event(), s.stage(), s.message(), s.details(), encoder.frame(s.snapshot()))).toList();
        var committed = encoder.frame(source.committed());
        var trace = new Trace<>(source.schemaVersion(), source.collection(), source.operation(), source.result(), before, steps, committed);
        return new CompactLinkedTrace(response.schemaVersion(), response.sessionId(), response.revision(), "linked-frames-v1", trace,
                List.copyOf(encoder.nodes.keySet()), List.copyOf(encoder.chains.keySet()));
    }
    private static class Encoder {
        final Map<LinkedListSnapshot.Node, Integer> nodes = new LinkedHashMap<>();
        final Map<List<Integer>, Integer> chains = new LinkedHashMap<>();
        Frame frame(LinkedListSnapshot s) {
            var refs = s.nodes().stream().map(n -> nodes.computeIfAbsent(n, ignored -> nodes.size())).toList();
            int chain = chains.computeIfAbsent(refs, ignored -> chains.size());
            return new Frame(s.collection(), s.phase(), s.size(), s.capacity(), s.first(), s.last(), chain);
        }
    }
}
