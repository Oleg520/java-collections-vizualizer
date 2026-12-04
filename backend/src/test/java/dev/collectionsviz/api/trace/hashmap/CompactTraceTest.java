package dev.collectionsviz.api.trace.hashmap;

import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.collections.hashmap.HashMapEngine;
import dev.collectionsviz.core.collections.hashmap.HashMapSnapshot;

import java.util.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static dev.collectionsviz.api.trace.CompactTraceDecoders.decode;
import static org.junit.jupiter.api.Assertions.*;

class CompactTraceTest {
    @Test
    void encodingIsLosslessForEveryFrameIncludingLargeTreeSplit() throws Exception {
        var engine = new HashMapEngine(64);
        Trace<HashMapSnapshot> source = null;
        for (int i = 0; i < 97; i++)
            source = engine.execute(new Operation(OperationType.PUT,
                    KeySpec.collision(String.format("%03d", i) + "\0".repeat(61), i % 2 == 0 ? 1 : 129),
                    "\0".repeat(128)));
        var response = new SessionTrace<>(2, UUID.randomUUID(), 97, source);
        var compact = CompactTrace.encode(response);
        assertEquals(source.before(), decode(compact.trace().before(), compact.nodePool()));
        assertEquals(source.committed(), decode(compact.trace().committed(), compact.nodePool()));
        assertEquals(source.steps().size(), compact.trace().steps().size());
        for (int i = 0; i < source.steps().size(); i++) {
            var expected = source.steps().get(i);
            var actual = compact.trace().steps().get(i);
            assertEquals(expected.snapshot(), decode(actual.snapshot(), compact.nodePool()));
            assertEquals(expected.event(), actual.event());
            assertEquals(expected.details(), actual.details());
            assertEquals(expected.index(), actual.index());
            assertEquals(expected.message(), actual.message());
        }
        // Guard the measured worst case; the old full format required ~129 MB.
        int bytes = new ObjectMapper().writeValueAsBytes(compact).length;
        assertTrue(bytes < 8 * 1024 * 1024, "compact response budget: " + bytes);
        assertTrue(compact.nodePool().size() < 5000);
    }

    @Test
    void physicalCopiesSurviveAsymmetricSplitRoundTrips() {
        for (int low : List.of(6, 2)) {
            var engine = new HashMapEngine(64);
            Trace<HashMapSnapshot> last = null;
            for (int i = 0; i < low; i++)
                engine.execute(new Operation(OperationType.PUT, KeySpec.collision("L" + i, 1), "L"));
            for (int i = 0; i < 7; i++)
                engine.execute(new Operation(OperationType.PUT, KeySpec.collision("H" + i, 65), "H"));
            for (int i = 0; engine.snapshot().size() < 49; i++)
                last = engine.execute(new Operation(OperationType.PUT, KeySpec.collision("F" + i, 2 + i % 30), "F"));
            var encoded = CompactTrace.encode(new SessionTrace<>(2, UUID.randomUUID(), 49, last));
            assertEquals(2, encoded.schemaVersion());
            assertEquals("node-table-v2", encoded.encoding());
            for (int i = 0; i < last.steps().size(); i++)
                assertEquals(last.steps().get(i).snapshot(),
                        decode(encoded.trace().steps().get(i).snapshot(), encoded.nodePool()));
            var key = low == 6 ? "L3" : "L1";
            var copies = encoded.trace().steps().stream()
                    .filter(step -> step.event().equals("TREE_DIRECTION") && "TREEIFY".equals(step.details().get("context")))
                    .map(step -> decode(step.snapshot(), encoded.nodePool()))
                    .map(frame -> java.util.stream.Stream.concat(frame.buckets().stream(), frame.pendingBuckets().stream())
                            .flatMap(bucket -> bucket.nodes().stream()).filter(node -> key.equals(node.key().value())).toList())
                    .filter(nodes -> nodes.size() == 2).findFirst().orElseThrow();
            assertEquals(copies.getFirst().id(), copies.getLast().id());
            assertEquals(2, copies.size());
            assertNotEquals(copies.get(0).objectId(), copies.get(1).objectId());
        }
    }

}
