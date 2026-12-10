package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.command.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class LinkedListEngineTest {
    private static Operation op(OperationType type, Integer index, Object value) {
        return Operation.array(type, index, value == null ? null : Element.of(value), null);
    }
    private static Operation element(OperationType type, Object value) {
        return Operation.array(type, null, Element.of(value), null);
    }
    @Test void linksAndIdentitySurviveInsertSetAndRemoval() {
        var engine = new LinkedListEngine();
        engine.execute(element(OperationType.ADD, "a"));
        engine.execute(element(OperationType.ADD, "c"));
        var original = engine.snapshot().nodes();
        engine.execute(op(OperationType.ADD_AT, 1, "b"));
        var nodes = engine.snapshot().nodes();
        assertEquals(original.get(0).id(), nodes.get(0).id());
        assertEquals(original.get(1).id(), nodes.get(2).id());
        assertEquals(nodes.get(1).id(), nodes.get(0).next());
        assertEquals(nodes.get(0).id(), nodes.get(1).prev());
        assertEquals(nodes.get(2).id(), nodes.get(1).next());
        engine.execute(op(OperationType.SET_AT, 1, "B"));
        assertEquals(nodes.get(1).id(), engine.snapshot().nodes().get(1).id());
        engine.execute(op(OperationType.REMOVE_AT, 1, null));
        assertEquals(original, engine.snapshot().nodes());
    }
    @Test void traversalAndSearchFollowJdkDirection() {
        var engine = new LinkedListEngine();
        for (int i = 0; i < 6; i++) engine.execute(element(OperationType.ADD, i));
        var trace = engine.execute(op(OperationType.GET_AT, 4, null));
        var followed = trace.steps().stream().filter(s -> s.event().equals("LINK_FOLLOWED")).toList();
        assertEquals(1, followed.size());
        assertEquals("prev", followed.get(0).details().get("direction"));
        var search = engine.execute(element(OperationType.LAST_INDEX_OF, 2));
        assertEquals(2, search.result().intValue());
        assertEquals(4, search.steps().stream().filter(s -> s.event().equals("ELEMENT_COMPARED")).count());
    }
    @Test void nullAndBoundsDoNotMutateOnFailure() {
        var engine = new LinkedListEngine();
        engine.execute(element(OperationType.ADD, null));
        assertEquals(0, engine.execute(element(OperationType.INDEX_OF, null)).result().intValue());
        assertTrue(engine.execute(element(OperationType.REMOVE_ELEMENT, null)).result().booleanValue());
        var before = engine.snapshot();
        assertThrows(InputException.class, () -> engine.execute(op(OperationType.REMOVE_AT, 0, null)));
        assertEquals(before, engine.snapshot());
    }
    @Test void seededOperationsMatchJavaLinkedListAndMaintainInvariants() {
        var engine = new LinkedListEngine();
        var expected = new LinkedList<Object>();
        var random = new Random(91);
        for (int step = 0; step < 1000; step++) {
            Object value = switch (random.nextInt(3)) { case 0 -> null; case 1 -> random.nextInt(8); default -> "s" + random.nextInt(8); };
            int action = random.nextInt(6);
            if (expected.isEmpty() || (action == 0 && expected.size() < 128)) {
                int index = random.nextInt(expected.size() + 1);
                engine.execute(Operation.array(OperationType.ADD_AT, index, Element.of(value), null));
                expected.add(index, value);
            } else if (action == 1) {
                int index = random.nextInt(expected.size());
                assertEquals(Element.of(expected.remove(index)), engine.execute(op(OperationType.REMOVE_AT, index, null)).result().element());
            } else if (action == 2) {
                int index = random.nextInt(expected.size());
                assertEquals(Element.of(expected.set(index, value)), engine.execute(Operation.array(OperationType.SET_AT, index, Element.of(value), null)).result().element());
            } else if (action == 3) {
                assertEquals(expected.indexOf(value), engine.execute(element(OperationType.INDEX_OF, value)).result().intValue());
            } else if (action == 4) {
                assertEquals(expected.lastIndexOf(value), engine.execute(element(OperationType.LAST_INDEX_OF, value)).result().intValue());
            } else {
                assertEquals(expected.remove(value), engine.execute(element(OperationType.REMOVE_ELEMENT, value)).result().booleanValue());
            }
            var snapshot = engine.snapshot();
            assertEquals(expected.size(), snapshot.size());
            assertEquals(expected.stream().map(Element::of).toList(), snapshot.nodes().stream().map(LinkedListSnapshot.Node::element).toList());
            for (int i = 0; i < snapshot.size(); i++) {
                var n = snapshot.nodes().get(i);
                assertEquals(i == 0 ? null : snapshot.nodes().get(i - 1).id(), n.prev());
                assertEquals(i + 1 == snapshot.size() ? null : snapshot.nodes().get(i + 1).id(), n.next());
            }
            assertEquals(snapshot.size() == 0 ? null : snapshot.nodes().getFirst().id(), snapshot.first());
            assertEquals(snapshot.size() == 0 ? null : snapshot.nodes().getLast().id(), snapshot.last());
        }
    }

    @Test void clearRecordsEveryLinkReadAndPhysicalCleanup() {
        var engine = new LinkedListEngine();
        engine.execute(element(OperationType.ADD, "a"));
        engine.execute(element(OperationType.ADD, "b"));
        var trace = engine.execute(op(OperationType.CLEAR, null, null));
        assertEquals(2, trace.steps().stream().filter(s -> s.event().equals("LINK_FOLLOWED")).count());
        var cleared = trace.steps().stream().filter(s -> s.event().equals("NODE_CLEARED")).toList();
        assertEquals(2, cleared.size());
        assertNull(cleared.getFirst().snapshot().nodes().getFirst().next());
        assertEquals(Element.of(null), cleared.getFirst().snapshot().nodes().getFirst().element());
        assertEquals(0, trace.committed().size());
    }
    @Test void maxSizeSearchAndClearProduceBoundedTrace() {
        var engine = new LinkedListEngine();
        for (int i = 0; i < 128; i++) engine.execute(element(OperationType.ADD, i));
        var search = engine.execute(element(OperationType.INDEX_OF, -1));
        assertEquals(128, search.steps().stream().filter(s -> s.event().equals("ELEMENT_COMPARED")).count());
        assertEquals(128, search.steps().stream().filter(s -> s.event().equals("LINK_FOLLOWED")).count());
        assertThrows(InputException.class, () -> engine.execute(element(OperationType.ADD, "overflow")));
        var clear = engine.execute(op(OperationType.CLEAR, null, null));
        assertEquals(259, clear.steps().size());
        assertEquals(0, engine.snapshot().size());
    }

}
