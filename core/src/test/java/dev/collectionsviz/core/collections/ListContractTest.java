package dev.collectionsviz.core.collections;

import dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.command.*;
import dev.collectionsviz.core.registry.CollectionRegistry;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ListContractTest {
    @ParameterizedTest
    @EnumSource(value = CollectionType.class, names = {"ARRAY_LIST", "LINKED_LIST"})
    void agreesWithJavaListAfterEveryCommand(CollectionType collection) {
        var engine = CollectionRegistry.STANDARD.require(collection).create(null);
        List<Object> model = collection == CollectionType.ARRAY_LIST ? new ArrayList<>() : new LinkedList<>();
        var random = new Random(35719);
        var operations = List.of(OperationType.ADD, OperationType.ADD_AT, OperationType.GET_AT,
                OperationType.SET_AT, OperationType.REMOVE_AT, OperationType.INDEX_OF);
        for (int step = 0; step < 500; step++) {
            var type = operations.get(random.nextInt(operations.size()));
            Object value = Arrays.asList(null, 1, "1", "").get(random.nextInt(4));
            Integer index = switch (type) {
                case GET_AT, SET_AT, REMOVE_AT, ADD_AT -> random.nextInt(model.size() + 2) - 1;
                default -> null;
            };
            var element = switch (type) {
                case ADD, ADD_AT, INDEX_OF, SET_AT -> Element.of(value);
                default -> null;
            };
            var op = Operation.array(type, index, element, null);
            var before = engine.snapshot();
            try {
                var result = switch (type) {
                    case ADD -> Result.array("BOOLEAN", null, model.add(value), null);
                    case ADD_AT -> {
                        model.add(index, value);
                        yield Result.array("VOID", null, null, null);
                    }
                    case GET_AT -> Result.array("ELEMENT", Element.of(model.get(index)), null, null);
                    case SET_AT -> Result.array("ELEMENT", Element.of(model.set(index, value)), null, null);
                    case REMOVE_AT -> Result.array("ELEMENT", Element.of(model.remove(index.intValue())), null, null);
                    case INDEX_OF -> Result.array("INT", null, null, model.indexOf(value));
                    default -> throw new AssertionError(type);
                };
                var trace = engine.execute(op);
                assertEquals(result, trace.result());
                assertEquals(before, trace.before());
            } catch (IndexOutOfBoundsException error) {
                assertThrows(InputException.class, () -> engine.execute(op));
                assertEquals(before, engine.snapshot());
            }
            assertEquals(model.stream().map(Element::of).toList(), elements(engine.snapshot()));
        }
        for (var type : List.of(OperationType.CLEAR, OperationType.RESET)) {
            engine.execute(Operation.array(OperationType.ADD, null, Element.of(null), null));
            engine.execute(Operation.array(type, null, null, null));
            assertEquals(List.of(), elements(engine.snapshot()));
        }
    }

    private List<Element> elements(Snapshot state) {
        if (state instanceof ArrayListSnapshot a)
            return a.buffer().cells().stream().limit(a.size()).map(cell -> cell.element()).toList();
        return ((LinkedListSnapshot) state).nodes().stream().map(LinkedListSnapshot.NodeView::item).toList();
    }
}
