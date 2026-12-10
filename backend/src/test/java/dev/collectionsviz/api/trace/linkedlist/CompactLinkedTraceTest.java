package dev.collectionsviz.api.trace.linkedlist;

import dev.collectionsviz.api.dto.SessionTrace;
import dev.collectionsviz.core.collections.linkedlist.*;
import dev.collectionsviz.core.protocol.command.*;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CompactLinkedTraceTest {
    private static LinkedListSnapshot decode(CompactLinkedTrace.Frame frame, CompactLinkedTrace wire) {
        return new LinkedListSnapshot(frame.collection(), frame.phase(), frame.size(), frame.capacity(), frame.first(), frame.last(),
                wire.chainPool().get(frame.chainRef()).stream().map(wire.nodePool()::get).toList());
    }
    @Test void compactPreservesEveryFullFrameIncludingClear() {
        var engine = new LinkedListEngine();
        for (int i = 0; i < 128; i++) engine.execute(Operation.array(OperationType.ADD, null, Element.of(i), null));
        var full = engine.execute(Operation.array(OperationType.CLEAR, null, null, null));
        var compact = CompactLinkedTrace.encode(new SessionTrace<>(1, UUID.randomUUID(), 1, full));
        assertEquals(full.before(), decode(compact.trace().before(), compact));
        assertEquals(full.committed(), decode(compact.trace().committed(), compact));
        for (int i = 0; i < full.steps().size(); i++) {
            assertEquals(full.steps().get(i).snapshot(), decode(compact.trace().steps().get(i).snapshot(), compact));
        }
        assertTrue(compact.nodePool().size() < full.steps().size() * 2);
    }
}
