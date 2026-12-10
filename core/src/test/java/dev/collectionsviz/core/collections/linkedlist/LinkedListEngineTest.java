package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.*;
import org.junit.jupiter.api.Test;

import java.util.*;

import static dev.collectionsviz.core.protocol.command.OperationType.*;
import static org.junit.jupiter.api.Assertions.*;

class LinkedListEngineTest {
    final LinkedListEngine engine = new LinkedListEngine(null);

    Trace<LinkedListSnapshot> run(OperationType type, Integer index, Element element) {
        var trace = engine.execute(Operation.array(type, index, element, null));
        checkLinks(trace.committed());
        return trace;
    }

    private void checkLinks(LinkedListSnapshot s) {
        assertEquals(s.size(), s.nodes().size());
        var ids = s.nodes().stream().map(LinkedListSnapshot.NodeView::id).toList();
        assertEquals(ids.size(), new HashSet<>(ids).size());
        assertEquals(ids.isEmpty() ? null : ids.getFirst(), s.first());
        assertEquals(ids.isEmpty() ? null : ids.getLast(), s.last());
        for (int i = 0; i < ids.size(); i++) {
            assertEquals(i == 0 ? null : ids.get(i - 1), s.nodes().get(i).prev());
            assertEquals(i + 1 == ids.size() ? null : ids.get(i + 1), s.nodes().get(i).next());
        }
    }

    @Test
    void traversesFromTheOpenJdkEndpointAndSharesReadOnlyTopology() {
        for (int i = 0; i < 128; i++) run(ADD, null, Element.of(i));
        for (int index : List.of(0, 63, 64, 127)) {
            var trace = run(GET_AT, index, null);
            var hops = trace.steps().stream().filter(s -> s.event().equals("LINK_FOLLOWED")).toList();
            assertEquals(Math.min(index, 127 - index), hops.size());
            for (var hop : hops) {
                var d = hop.details();
                assertEquals(index < 64 ? "next" : "prev", d.get("direction"));
                assertEquals((long) d.get("fromId") + (index < 64 ? 1 : -1), d.get("nodeId"));
                assertSame(trace.before().nodes(), hop.snapshot().nodes());
            }
        }
        var miss = run(LAST_INDEX_OF, null, Element.of(-1));
        assertEquals(128, miss.steps().stream().filter(s -> s.event().equals("ITEM_COMPARED")).count());
        assertEquals(128, miss.steps().stream().filter(s -> s.event().equals("LINK_FOLLOWED")).count());
        assertNull(miss.steps().get(miss.steps().size() - 2).details().get("nodeId"));
        var before = engine.snapshot();
        assertThrows(InputException.class, () -> run(ADD_FIRST, null, Element.of(null)));
        assertEquals(before, engine.snapshot());
    }

    @Test
    void keepsPhysicalIdentityAcrossDuplicatesSetUnlinkAndReset() {
        var model = new LinkedList<Object>();
        var random = new Random(1745);
        var types = List.of(ADD_FIRST, ADD_LAST, GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST,
                REMOVE_ELEMENT, SET_AT, LAST_INDEX_OF, INDEX_OF);
        for (int i = 0; i < 600; i++) {
            var type = types.get(random.nextInt(types.size()));
            Object v = Arrays.asList(null, 2, "2", "").get(random.nextInt(4));
            var before = engine.snapshot();
            var element = Element.of(v);
            switch (type) {
                case ADD_FIRST -> { model.addFirst(v); run(type, null, element); }
                case ADD_LAST -> { model.addLast(v); run(type, null, element); }
                case INDEX_OF, LAST_INDEX_OF -> assertEquals(type == INDEX_OF ? model.indexOf(v) : model.lastIndexOf(v),
                        run(type, null, element).result().intValue());
                case REMOVE_ELEMENT -> {
                    var ids = new ArrayList<>(before.nodes().stream().map(LinkedListSnapshot.NodeView::id).toList());
                    int index = model.indexOf(v);
                    if (index >= 0) ids.remove(index);
                    assertEquals(model.remove(v), run(type, null, element).result().booleanValue());
                    assertEquals(ids, engine.snapshot().nodes().stream().map(LinkedListSnapshot.NodeView::id).toList());
                }
                case SET_AT -> {
                    if (model.isEmpty()) continue;
                    int index = random.nextInt(model.size());
                    var old = model.set(index, v);
                    assertEquals(Element.of(old), run(type, index, element).result().element());
                    assertEquals(before.nodes().get(index).id(), engine.snapshot().nodes().get(index).id());
                }
                default -> {
                    if (model.isEmpty()) {
                        assertThrows(InputException.class, () -> run(type, null, null));
                        assertEquals(before, engine.snapshot());
                    } else {
                        var old = switch (type) {
                            case GET_FIRST -> model.getFirst();
                            case GET_LAST -> model.getLast();
                            case REMOVE_FIRST -> model.removeFirst();
                            case REMOVE_LAST -> model.removeLast();
                            default -> throw new AssertionError(type);
                        };
                        assertEquals(Element.of(old), run(type, null, null).result().element());
                    }
                }
            }
            assertEquals(model.stream().map(Element::of).toList(), engine.snapshot().nodes().stream()
                    .map(LinkedListSnapshot.NodeView::item).toList());
        }
        long id = run(ADD_LAST, null, Element.of(0)).committed().last();
        run(RESET, null, null);
        assertTrue(run(ADD, null, Element.of(0)).committed().first() > id);
    }

    @Test
    void clearSavesNextAndClearsEachPhysicalNodeBeforeDroppingEndpoints() {
        for (int i = 0; i < 3; i++) run(ADD, null, Element.of(i));
        var trace = run(CLEAR, null, null);
        var cleared = trace.steps().stream().filter(s -> s.event().equals("NODE_CLEARED")).toList();
        assertEquals(3, cleared.size());
        for (int i = 0; i < 3; i++) {
            var s = cleared.get(i).snapshot();
            assertEquals(trace.before().first(), s.first());
            assertEquals(trace.before().last(), s.last());
            assertEquals(3, s.size());
            var n = s.nodes().get(i);
            assertNull(n.prev());
            assertNull(n.next());
            assertEquals(Element.of(null), n.item());
            assertEquals(Element.of(i), trace.before().nodes().get(i).item());
        }
    }
}
