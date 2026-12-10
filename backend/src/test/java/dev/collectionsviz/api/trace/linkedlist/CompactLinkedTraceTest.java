package dev.collectionsviz.api.trace.linkedlist;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.api.trace.CompactTraceDecoders;
import dev.collectionsviz.core.collections.linkedlist.LinkedListEngine;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompactLinkedTraceTest {
    @Test
    void maximumSizeSearchRoundTripsAndKeepsTheCompactTraceBounded() throws Exception {
        var engine = new LinkedListEngine();
        for (int i = 0; i < LinkedListEngine.MAX_SIZE; i++)
            engine.execute(Operation.array(OperationType.ADD, null, Element.of("\0".repeat(128)), null));

        Trace<LinkedListSnapshot> source = engine.execute(
                Operation.array(OperationType.INDEX_OF, null, Element.of("absent"), null));
        var compact = CompactLinkedTrace.encode(new SessionTrace<>(3, UUID.randomUUID(), 129, source));
        var decode = (java.util.function.IntFunction<LinkedListSnapshot>) ref -> CompactTraceDecoders.decode(
                compact.framePool().get(ref), compact.nodePool());
        assertEquals(LinkedListEngine.MAX_SIZE, compact.nodePool().size());
        assertEquals(128, source.steps().stream().filter(step -> step.event().equals("ELEMENT_COMPARED")).count());
        assertEquals(127, source.steps().stream().filter(step -> step.event().equals("LINK_TRAVERSED")).count());

        assertEquals(source.before(), decode.apply(compact.trace().before()));
        assertEquals(source.committed(), decode.apply(compact.trace().committed()));
        assertEquals(source.steps().size(), compact.trace().steps().size());
        for (int i = 0; i < source.steps().size(); i++) {
            var expected = source.steps().get(i);
            var actual = compact.trace().steps().get(i);
            assertEquals(expected.snapshot(), decode.apply(actual.snapshot()));
            assertEquals(expected.event(), actual.event());
            assertEquals(expected.details(), actual.details());
            assertEquals(expected.index(), actual.index());
        }

        var json = new ObjectMapper();
        int compactBytes = json.writeValueAsBytes(compact).length;
        int fullBytes = json.writeValueAsBytes(new SessionTrace<>(3, compact.sessionId(), 129, source)).length;
        System.out.println("LinkedList maximum search: compact=" + compactBytes + ", full=" + fullBytes);
        assertTrue(compactBytes < 256 * 1024, "compact response budget: " + compactBytes);
        assertTrue(fullBytes > compactBytes * 10, "full=" + fullBytes + ", compact=" + compactBytes);
    }
}
