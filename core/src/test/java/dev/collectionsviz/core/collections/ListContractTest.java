package dev.collectionsviz.core.collections;

import dev.collectionsviz.core.collections.arraylist.ArrayListEngine;
import dev.collectionsviz.core.collections.arraylist.ArrayListSnapshot;
import dev.collectionsviz.core.collections.linkedlist.LinkedListEngine;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot;
import dev.collectionsviz.core.engine.CollectionEngine;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Snapshot;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.Random;

import static dev.collectionsviz.core.protocol.command.OperationType.*;
import static org.junit.jupiter.api.Assertions.*;

class ListContractTest {
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void sharedCommandsMatchTheJdk(boolean linked) {
        CollectionEngine<? extends Snapshot> engine = linked ? new LinkedListEngine() : new ArrayListEngine();
        List<Object> jdk = linked ? new LinkedList<>() : new ArrayList<>();
        var values = Arrays.asList(null, "null", 42, "42", "", Integer.MIN_VALUE, Integer.MAX_VALUE);
        var random = new Random(21);
        for (int i = 0; i < 500; i++) {
            var value = values.get(random.nextInt(values.size()));
            var element = Element.of(value);
            int index = jdk.isEmpty() ? 0 : random.nextInt(jdk.size());
            switch (jdk.isEmpty() ? 0 : random.nextInt(8)) {
                case 0 -> assertEquals(jdk.add(value),
                        engine.execute(Operation.array(ADD, null, element, null)).result().booleanValue());
                case 1 -> {
                    int position = random.nextInt(jdk.size() + 1);
                    jdk.add(position, value);
                    assertEquals("VOID", engine.execute(Operation.array(ADD_AT, position, element, null)).result().kind());
                }
                case 2 -> assertEquals(Element.of(jdk.get(index)),
                        engine.execute(Operation.array(GET_AT, index, null, null)).result().element());
                case 3 -> assertEquals(Element.of(jdk.set(index, value)),
                        engine.execute(Operation.array(SET_AT, index, element, null)).result().element());
                case 4 -> assertEquals(Element.of(jdk.remove(index)),
                        engine.execute(Operation.array(REMOVE_AT, index, null, null)).result().element());
                case 5 -> assertEquals(jdk.indexOf(value),
                        engine.execute(Operation.array(INDEX_OF, null, element, null)).result().intValue());
                case 6 -> {
                    jdk.clear();
                    assertEquals("VOID", engine.execute(Operation.array(CLEAR, null, null, null)).result().kind());
                }
                case 7 -> {
                    jdk.clear();
                    assertEquals("RESET", engine.execute(Operation.array(RESET, null, null, null)).result().kind());
                }
                default -> throw new AssertionError();
            }
            var snapshot = engine.snapshot();
            var elements = switch (snapshot) {
                case ArrayListSnapshot s -> s.buffer().cells().subList(0, s.size()).stream()
                        .map(cell -> cell.element()).toList();
                case LinkedListSnapshot s -> s.nodes().stream().map(LinkedListSnapshot.Node::element).toList();
                default -> throw new AssertionError(snapshot);
            };
            assertEquals(jdk.stream().map(Element::of).toList(), elements);
            assertThrows(InputException.class,
                    () -> engine.execute(Operation.array(GET_AT, jdk.size(), null, null)));
            assertEquals(snapshot, engine.snapshot());
        }
    }
}
