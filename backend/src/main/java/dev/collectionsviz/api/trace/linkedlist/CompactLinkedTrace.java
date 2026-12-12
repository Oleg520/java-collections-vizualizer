// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.api.trace.linkedlist;

import dev.collectionsviz.api.dto.CompactTraceResponse;
import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot.Node;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Traversal frames share a topology; topology versions share unchanged node versions. */
public record CompactLinkedTrace(int schemaVersion, UUID sessionId, long revision, String encoding,
                                 Trace<Frame> trace, List<Topology> topologyPool,
                                 List<Node> nodePool) implements CompactTraceResponse {
    public record Frame(String collection, String phase, int topologyRef) {
    }

    public record Topology(int size, Long first, Long last, List<Integer> nodeRefs) {
    }

    public static CompactLinkedTrace encode(SessionTrace<LinkedListSnapshot> response) {
        var encoder = new Encoder();
        var source = response.trace();
        var before = encoder.frame(source.before());
        var steps = source.steps().stream()
                .map(s -> new Step<>(s.index(), s.operation(), s.event(), s.stage(), s.message(), s.details(),
                        encoder.frame(s.snapshot()))).toList();
        var trace = new Trace<>(source.schemaVersion(), source.collection(), source.operation(), source.result(),
                before, steps, encoder.frame(source.committed()));
        return new CompactLinkedTrace(response.schemaVersion(), response.sessionId(), response.revision(),
                "linked-frames-v1", trace, List.copyOf(encoder.topologies), List.copyOf(encoder.nodes.keySet()));
    }

    private static final class Encoder {
        final Map<Node, Integer> nodes = new LinkedHashMap<>();
        private record Header(int size, Long first, Long last) { }

        final Map<List<Node>, List<Integer>> nodeRefs = new IdentityHashMap<>();
        final Map<List<Node>, Map<Header, Integer>> topologyRefs = new IdentityHashMap<>();
        final List<Topology> topologies = new ArrayList<>();

        Frame frame(LinkedListSnapshot snapshot) {
            var header = new Header(snapshot.size(), snapshot.first(), snapshot.last());
            var byHeader = topologyRefs.computeIfAbsent(snapshot.nodes(), ignored -> new HashMap<>());
            int ref = byHeader.computeIfAbsent(header, key -> {
                var refs = nodeRefs.computeIfAbsent(snapshot.nodes(), chain -> chain.stream()
                        .map(node -> nodes.computeIfAbsent(node, n -> nodes.size())).toList());
                topologies.add(new Topology(key.size(), key.first(), key.last(), refs));
                return topologies.size() - 1;
            });
            return new Frame(snapshot.collection(), snapshot.phase(), ref);
        }
    }
}
