package dev.collectionsviz.core.engine;

import dev.collectionsviz.core.collections.arraylist.ArrayListEngine;
import dev.collectionsviz.core.collections.linkedlist.LinkedListEngine;
import dev.collectionsviz.core.protocol.command.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class ListContractTest {
    static Stream<Supplier<CollectionEngine<?>>> engines() {
        return Stream.of(ArrayListEngine::new, LinkedListEngine::new);
    }
    @ParameterizedTest @MethodSource("engines")
    void sharedOperationsMatchJdk(Supplier<CollectionEngine<?>> factory) {
        var engine = factory.get();
        List<Object> expected = new ArrayList<>();
        var random = new Random(73);
        for (int step = 0; step < 500; step++) {
            Object value = switch (random.nextInt(3)) { case 0 -> null; case 1 -> random.nextInt(10); default -> "s" + random.nextInt(10); };
            int action = random.nextInt(5);
            if (expected.isEmpty() || (action == 0 && expected.size() < 128)) {
                int index = random.nextInt(expected.size() + 1);
                engine.execute(Operation.array(OperationType.ADD_AT, index, Element.of(value), null));
                expected.add(index, value);
            } else if (action == 1) {
                int index = random.nextInt(expected.size());
                assertEquals(Element.of(expected.remove(index)), engine.execute(Operation.array(OperationType.REMOVE_AT, index, null, null)).result().element());
            } else if (action == 2) {
                int index = random.nextInt(expected.size());
                assertEquals(Element.of(expected.set(index, value)), engine.execute(Operation.array(OperationType.SET_AT, index, Element.of(value), null)).result().element());
            } else if (action == 3) {
                int index = random.nextInt(expected.size());
                assertEquals(Element.of(expected.get(index)), engine.execute(Operation.array(OperationType.GET_AT, index, null, null)).result().element());
            } else {
                assertEquals(expected.indexOf(value), engine.execute(Operation.array(OperationType.INDEX_OF, null, Element.of(value), null)).result().intValue());
            }
        }
    }
}
