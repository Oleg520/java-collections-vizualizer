package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.LinkedList;
import java.util.stream.IntStream;

import static dev.collectionsviz.core.protocol.command.OperationType.*;
import static org.junit.jupiter.api.Assertions.*;

class LinkedListEngineTest {
    private final LinkedListEngine engine = new LinkedListEngine();

    @Test
    void indexedTraversalUsesOpenJdkHalfRuleAndTailInsertionSkipsTraversal() {
        for (int i = 0; i < 6; i++) run(ADD, null, i);
        assertWalk(run(GET_AT, 2, null), "first", "next", List.of(2L, 3L));
        assertWalk(run(GET_AT, 3, null), "last", "prev", List.of(5L, 4L));
        assertWalk(run(ADD_AT, 6, 6), null, null, List.of());
        assertWalk(run(GET_LAST, null, null), "last", null, List.of());
        assertWalk(run(GET_FIRST, null, null), "first", null, List.of());
    }

    @Test
    void nodeIdentitySurvivesRelinkingAndReplacementAndIsNeverReusedOnReset() {
        for (int i = 0; i < 3; i++) run(ADD, null, i);
        var insert = run(ADD_AT, 1, "x");
        assertEquals(List.of(1L, 4L, 2L, 3L), ids(insert.committed()));
        assertEquals(List.of(1L, 2L, 3L), ids(insert.before()));
        var set = run(SET_AT, 1, null);
        assertEquals(Element.of("x"), set.result().element());
        assertEquals(ids(set.before()), ids(set.committed()));
        assertEquals(Element.of(null), set.committed().nodes().get(1).element());
        assertEquals(Element.of(null), run(REMOVE_AT, 1, null).result().element());
        assertEquals(ids(insert.before()), ids(engine.snapshot()));
        run(RESET, null, null);
        assertEquals(List.of(5L), ids(run(ADD_FIRST, null, "y").committed()));
    }

    @Test
    void dequeSearchAndRemovalHaveJdkResultsWithNullAndDuplicates() {
        var jdk = new LinkedList<Object>();
        for (Object value : new Object[] {null, "null", 17, null, 17}) {
            jdk.addLast(value);
            run(ADD_LAST, null, value);
        }
        var reverse = run(LAST_INDEX_OF, null, null);
        assertEquals(jdk.lastIndexOf(null), reverse.result().intValue());
        assertWalk(reverse, "last", "prev", List.of(4L));
        assertEquals(List.of(5L, 4L), compared(reverse));
        assertEquals(jdk.remove((Object) 17), run(REMOVE_OBJECT, null, 17).result().booleanValue());
        assertEquals(jdk.indexOf(17), run(INDEX_OF, null, 17).result().intValue());
        assertEquals(Element.of(jdk.removeFirst()), run(REMOVE_FIRST, null, null).result().element());
        assertEquals(Element.of(jdk.removeLast()), run(REMOVE_LAST, null, null).result().element());
        assertEquals(Element.of(jdk.getFirst()), run(GET_FIRST, null, null).result().element());
        assertEquals(Element.of(jdk.getLast()), run(GET_LAST, null, null).result().element());
        assertFalse(run(REMOVE_OBJECT, null, "missing").result().booleanValue());
        run(CLEAR, null, null);
        for (var type : List.of(GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST)) {
            var e = assertThrows(InputException.class, () -> run(type, null, null));
            assertEquals("LINKED_EMPTY", e.reason());
            assertEquals(List.of(), ids(engine.snapshot()));
        }
    }

    @Test
    void fullSizeMissAndClearTraceAllHopsWithConsistentFrames() {
        for (int i = 0; i < 128; i++) run(ADD, null, i);
        var full = engine.snapshot();
        assertEquals("SIZE_LIMIT", assertThrows(InputException.class, () -> run(ADD_FIRST, null, 0)).reason());
        assertEquals(full, engine.snapshot());
        var miss = run(INDEX_OF, null, "missing");
        assertEquals(-1, miss.result().intValue());
        assertEquals(IntStream.rangeClosed(1, 128).mapToObj(i -> (long) i).toList(), compared(miss));
        var targets = new java.util.ArrayList<>(IntStream.rangeClosed(2, 128).mapToObj(i -> (long) i).toList());
        targets.add(null);
        assertWalk(miss, "first", "next", targets);
        assertWalk(run(CLEAR, null, null), "first", "next", targets);
        assertEquals(List.of(), ids(engine.snapshot()));
    }

    private Trace<LinkedListSnapshot> run(OperationType type, Integer index, Object value) {
        boolean valued = switch (type) {
            case ADD, ADD_FIRST, ADD_LAST, ADD_AT, SET_AT, INDEX_OF, LAST_INDEX_OF, REMOVE_OBJECT -> true;
            default -> false;
        };
        var trace = engine.execute(Operation.array(type, index, valued ? Element.of(value) : null, null));
        check(trace.before());
        trace.steps().forEach(step -> check(step.snapshot()));
        check(trace.committed());
        return trace;
    }

    private static void check(LinkedListSnapshot snapshot) {
        var nodes = snapshot.nodes();
        assertEquals(nodes.size(), snapshot.size());
        var ids = ids(snapshot);
        assertEquals(ids.stream().distinct().toList(), ids);
        assertEquals(nodes.isEmpty() ? null : ids.getFirst(), snapshot.first());
        assertEquals(nodes.isEmpty() ? null : ids.getLast(), snapshot.last());
        for (int i = 0; i < nodes.size(); i++) {
            assertEquals(i == 0 ? null : ids.get(i - 1), nodes.get(i).prev());
            assertEquals(i == ids.size() - 1 ? null : ids.get(i + 1), nodes.get(i).next());
        }
    }

    private static List<Long> ids(LinkedListSnapshot snapshot) {
        return snapshot.nodes().stream().map(LinkedListSnapshot.Node::id).toList();
    }

    private static List<Long> compared(Trace<LinkedListSnapshot> trace) {
        return trace.steps().stream().filter(step -> step.event().equals("LINKED_COMPARED"))
                .map(step -> (Long) step.details().get("nodeId")).toList();
    }

    private static void assertWalk(Trace<LinkedListSnapshot> trace, String endpoint,
                                   String direction, List<Long> targets) {
        var anchor = trace.steps().stream().filter(step -> step.event().equals("LINKED_START")).findFirst();
        assertEquals(endpoint, anchor.map(step -> step.details().get("endpoint")).orElse(null));
        var hops = trace.steps().stream().filter(step -> step.event().equals("LINKED_HOP")).toList();
        assertEquals(targets, hops.stream().map(step -> (Long) step.details().get("nodeId")).toList());
        hops.forEach(step -> assertEquals(direction, step.details().get("direction")));
    }
}
