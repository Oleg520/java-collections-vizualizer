package dev.collectionsviz.core.collections;

import dev.collectionsviz.core.collections.arraylist.ArrayListEngine;
import dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListEngine;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.engine.CollectionEngine;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Shared List subset contract for the two independently implemented engines. */
class CollectionListContractTest {
    @Test void addGetSetRemoveSearchClearAndResetAgree() {
        runContract(new ArrayListEngine());
        runContract(new LinkedListEngine());
    }

    private static void runContract(CollectionEngine<?> engine) {
        exec(engine, OperationType.ADD, null, "A");
        exec(engine, OperationType.ADD, null, null);
        exec(engine, OperationType.ADD_AT, 1, 21);
        assertEquals(Arrays.asList("A", 21, null), contents(engine.snapshot()));
        assertEquals(Element.of(21), exec(engine, OperationType.GET_AT, 1, null).result().element());
        assertEquals(Element.of(21), exec(engine, OperationType.SET_AT, 1, "B").result().element());
        assertEquals(1, exec(engine, OperationType.INDEX_OF, null, "B").result().intValue());
        assertEquals(Element.of("B"), exec(engine, OperationType.REMOVE_AT, 1, null).result().element());
        assertEquals(Arrays.asList("A", null), contents(engine.snapshot()));
        exec(engine, OperationType.CLEAR, null, null);
        assertEquals(List.of(), contents(engine.snapshot()));
        exec(engine, OperationType.RESET, null, null);
        assertEquals(0, size(engine.snapshot()));
    }

    private static dev.collectionsviz.core.protocol.Trace<?> exec(CollectionEngine<?> engine, OperationType type,
                                                                   Integer index, Object value) {
        var element = switch (type) {
            case ADD, ADD_AT, SET_AT, INDEX_OF -> Element.of(value);
            default -> null;
        };
        return engine.execute(Operation.array(type,index,element,null));
    }

    private static List<Object> contents(Object snapshot) {
        if (snapshot instanceof ArrayListSnapshot a)
            return a.buffer().cells().subList(0,a.size()).stream().<Object>map(c->unwrap(c.element())).toList();
        var l=(LinkedListSnapshot)snapshot;
        return l.nodes().stream().<Object>map(n->unwrap(n.element())).toList();
    }
    private static int size(Object snapshot) {
        return snapshot instanceof ArrayListSnapshot a ? a.size() : ((LinkedListSnapshot) snapshot).size();
    }
    private static Object unwrap(Element e) { return switch(e.type()) { case NULL -> null; case STRING -> e.value(); case INTEGER -> Integer.valueOf(e.value()); }; }
}
