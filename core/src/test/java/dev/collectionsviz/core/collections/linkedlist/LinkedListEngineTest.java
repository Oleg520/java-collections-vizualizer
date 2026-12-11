package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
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
    void fullSizeMissAndClearRetainEveryPhysicalStep() {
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
        assertEquals(259, miss.steps().size());
        var clear = run(CLEAR, null, null);
        assertWalk(clear, "first", "next", targets);
        assertEquals(516, clear.steps().size());
        var lastWorking = clear.steps().get(514).snapshot();
        assertEquals(0, lastWorking.size());
        assertEquals(128, lastWorking.nodes().size());
        assertNull(lastWorking.first());
        assertNull(lastWorking.last());
        assertTrue(lastWorking.nodes().stream().allMatch(node ->
                node.prev() == null && node.next() == null && node.element().equals(Element.of(null))));
        assertEquals(full, clear.before());
        assertEquals(List.of(), ids(engine.snapshot()));
    }

    @Test
    void constructorRecordsEmptyFrontAndTailInsertionsBeforePublishingLinks() {
        var empty = run(ADD_FIRST, null, "A");
        assertConstructor(empty, null, version(1, null, null, null), version(1, "A", null, null));
        assertEquals(List.of("new#1", "item#1", "first", "last", "size"), writes(empty));

        var prepend = run(ADD_FIRST, null, null);
        assertConstructor(prepend, 1L, version(2, null, null, null), version(2, null, null, 1L));
        assertEquals(List.of("new#2", "next#2", "first", "prev#1", "size"), writes(prepend));

        var append = run(ADD_LAST, null, "B");
        assertConstructor(append, null, version(3, null, null, null), version(3, "B", null, null),
                version(3, "B", 1L, null));
        assertEquals(List.of("new#3", "item#3", "prev#3", "last", "next#1", "size"), writes(append));
    }

    @Test
    void middleInsertionShowsAllocationAndAsymmetricReferencesBeforeSizeChanges() {
        for (String item : List.of("A", "B", "C")) run(ADD, null, item);
        var trace = run(ADD_AT, 1, "X");
        assertConstructor(trace, 2L, version(4, null, null, null), version(4, "X", null, null),
                version(4, "X", null, 2L), version(4, "X", 1L, 2L));
        assertEquals(List.of("new#4", "item#4", "next#4", "prev#4", "prev#2", "next#1", "size"), writes(trace));
        var physical = trace.steps().stream().filter(step -> step.stage().equals("mutation")).toList();
        var changedSuccessor = physical.get(0).snapshot();
        assertEquals(List.of(1L, 2L, 3L, 4L), ids(changedSuccessor));
        assertEquals(4L, changedSuccessor.nodes().get(1).prev());
        assertEquals(2L, changedSuccessor.nodes().getFirst().next());
        assertEquals(4L, physical.get(1).snapshot().nodes().getFirst().next());
        assertEquals(3, physical.get(1).snapshot().size());
        assertSame(physical.get(1).snapshot().nodes(), physical.get(2).snapshot().nodes());
        assertEquals(List.of(1L, 4L, 2L, 3L), ids(trace.committed()));
    }

    private static void assertConstructor(Trace<LinkedListSnapshot> trace, Long successor,
                                          LinkedListSnapshot.Node... expected) {
        var before = trace.before();
        var frames = trace.steps().stream().filter(step -> step.stage().equals("constructor")).toList();
        assertEquals(expected.length, frames.size());
        assertEquals("LINKED_NODE_CREATED", frames.getFirst().event());
        assertEquals(successor, frames.getFirst().details().get("successorId"));
        for (int i = 0; i < expected.length; i++) {
            var frame = frames.get(i).snapshot();
            assertEquals("WORKING", frame.phase());
            assertEquals(before.size(), frame.size());
            assertEquals(before.first(), frame.first());
            assertEquals(before.last(), frame.last());
            assertEquals(before.nodes(), frame.nodes().subList(0, before.size()));
            assertEquals(before.size() + 1, frame.nodes().size());
            assertEquals(expected[i], frame.nodes().getLast());
        }
    }

    private static LinkedListSnapshot.Node version(long id, String item, Long prev, Long next) {
        return new LinkedListSnapshot.Node(id, Element.of(item), prev, next);
    }

    @Test
    void dequeAndIndexedRemovalFollowTheirOwnOpenJdkWriteOrder() {
        for (String item : List.of("A", "B", "C", "D", "E")) run(ADD, null, item);
        assertEquals(List.of("item#1", "next#1", "first", "prev#2", "size"),
                writes(run(REMOVE_FIRST, null, null)));
        assertEquals(List.of("item#5", "prev#5", "last", "next#4", "size"),
                writes(run(REMOVE_LAST, null, null)));
        assertEquals(List.of("next#2", "prev#3", "prev#4", "next#3", "item#3", "size"),
                writes(run(REMOVE_AT, 1, null)));
        assertEquals(List.of("first", "prev#4", "next#2", "item#2", "size"),
                writes(run(REMOVE_OBJECT, null, "B")));
        assertEquals(List.of("item#4", "last", "first", "size"), writes(run(REMOVE_LAST, null, null)));
        assertEquals(List.of("new#6", "first", "last", "size"), writes(run(ADD_FIRST, null, null)));
        assertEquals(List.of("first", "last", "size"), writes(run(REMOVE_FIRST, null, null)));
    }

    @Test
    void clearReadsLiveLinksAndKeepsClearedNodesInWorkingFrames() {
        run(ADD, null, "A");
        run(ADD, null, null);
        var trace = run(CLEAR, null, null);
        assertEquals(List.of("item#1", "next#1", "prev#2", "last", "first", "size"), writes(trace));
        var hop = trace.steps().stream().filter(step -> step.event().equals("LINKED_HOP")).findFirst().orElseThrow();
        assertEquals(2L, hop.snapshot().nodes().getFirst().next());
        var afterWrites = trace.steps().getLast().index() - 1;
        assertEquals(List.of(1L, 2L), ids(trace.steps().get(afterWrites).snapshot()));
        assertEquals(List.of(), ids(trace.committed()));
        assertEquals(List.of(), writes(run(CLEAR, null, null)));
    }

    private static List<String> writes(Trace<LinkedListSnapshot> trace) {
        var writes = new ArrayList<String>();
        for (var step : trace.steps()) {
            var id = step.details().get("nodeId");
            switch (step.event()) {
                case "LINKED_NODE_CREATED" -> writes.add("new#" + id);
                case "LINKED_ITEM_WRITTEN" -> writes.add("item#" + id);
                case "LINKED_REFERENCE_WRITTEN" ->
                        writes.add(step.details().get("field") + (id == null ? "" : "#" + id));
                case "LINKED_SIZE_WRITTEN" -> writes.add("size");
                default -> { }
            }
        }
        return writes;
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
        var ids = ids(snapshot);
        var unique = new HashSet<>(ids);
        assertEquals(ids.size(), unique.size());
        assertTrue(snapshot.size() >= 0 && snapshot.size() <= 128);
        assertTrue(snapshot.first() == null || unique.contains(snapshot.first()));
        assertTrue(snapshot.last() == null || unique.contains(snapshot.last()));
        for (var node : nodes) {
            assertTrue(node.prev() == null || unique.contains(node.prev()));
            assertTrue(node.next() == null || unique.contains(node.next()));
        }
        if (snapshot.phase().equals("WORKING")) return;
        assertEquals("COMMITTED", snapshot.phase());
        assertEquals(nodes.size(), snapshot.size());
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
