package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.engine.CollectionEngine;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.*;
import java.util.*;

/** Instrumented doubly linked list following the traversal and linking rules of OpenJDK 21. */
public final class LinkedListEngine implements CollectionEngine<LinkedListSnapshot> {
    public static final int MAX_SIZE = 128;
    private static final int MAX_VALUE_LENGTH = 128;
    private static final class Node {
        final long id;
        Object item;
        Node prev, next;
        Node(long id, Object item, Node prev, Node next) {
            this.id = id; this.item = item; this.prev = prev; this.next = next;
        }
    }
    private Node first, last;
    private int size;
    private long nextId = 1;
    private Operation current;
    private List<Step<LinkedListSnapshot>> steps;

    private static Object value(Element e) {
        if (e == null || e.type() == null) throw new InputException("ELEMENT_TYPE_REQUIRED", "Укажите тип element");
        if (e.type() == ElementType.NULL) {
            if (e.value() != null) throw new InputException("NULL_ELEMENT_VALUE", "NULL не имеет значения");
            return null;
        }
        if (e.value() == null || e.value().length() > MAX_VALUE_LENGTH)
            throw new InputException("VALUE_LENGTH", "Значение слишком длинное", "limit", MAX_VALUE_LENGTH);
        if (e.type() == ElementType.STRING) return e.value();
        try { return Integer.valueOf(e.value()); }
        catch (NumberFormatException ex) { throw new InputException("INTEGER_RANGE", "Integer вне диапазона"); }
    }

    @Override public Trace<LinkedListSnapshot> execute(Operation op) {
        if (op == null || op.type() == null) throw new InputException("LIST_OPERATION", "Укажите операцию");
        if (op.key() != null || op.value() != null || op.minCapacity() != null)
            throw new InputException("LIST_ARGUMENTS", "Недопустимые аргументы LinkedList");
        Object input = null;
        switch (op.type()) {
            case ADD, ADD_AT, SET_AT, INDEX_OF, LAST_INDEX_OF, REMOVE_ELEMENT, ADD_FIRST, ADD_LAST -> input = value(op.element());
            case GET_AT, REMOVE_AT, GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST, CLEAR, RESET -> {
                if (op.element() != null) throw new InputException("UNEXPECTED_ELEMENT", "Лишний element");
            }
            default -> throw new InputException("LIST_OPERATION", "Операция недоступна для LinkedList");
        }
        boolean indexed = Set.of(OperationType.ADD_AT, OperationType.GET_AT, OperationType.SET_AT, OperationType.REMOVE_AT).contains(op.type());
        if (!indexed && op.index() != null) throw new InputException("UNEXPECTED_INDEX", "Лишний index");
        if (indexed && (op.index() == null || op.index() < 0 || op.index() >= size + (op.type() == OperationType.ADD_AT ? 1 : 0)))
            throw new InputException("INDEX_RANGE", "Индекс вне диапазона", "index", op.index(), "size", size);
        if (Set.of(OperationType.ADD, OperationType.ADD_AT, OperationType.ADD_FIRST, OperationType.ADD_LAST).contains(op.type()) && size == MAX_SIZE)
            throw new InputException("SIZE_LIMIT", "Учебный лимит", "limit", MAX_SIZE);
        if (size == 0 && Set.of(OperationType.GET_FIRST, OperationType.GET_LAST, OperationType.REMOVE_FIRST, OperationType.REMOVE_LAST).contains(op.type()))
            throw new InputException("LIST_EMPTY", "Список пуст");
        LinkedListSnapshot before = snapshot();
        current = op; steps = new ArrayList<>();
        Result result = Result.array("VOID", null, null, null);
        try {
            emit("OPERATION_STARTED", "operation");
            switch (op.type()) {
                case ADD, ADD_LAST -> { linkBefore(input, null); if (op.type() == OperationType.ADD) result = Result.array("BOOLEAN", null, true, null); }
                case ADD_FIRST -> linkBefore(input, first);
                case ADD_AT -> linkBefore(input, op.index() == size ? null : node(op.index()));
                case GET_AT, SET_AT, REMOVE_AT -> {
                    Node n = node(op.index());
                    result = Result.array("ELEMENT", Element.of(n.item), null, null);
                    if (op.type() == OperationType.SET_AT) { n.item = input; emit("ELEMENT_REPLACED", "mutation", "nodeId", n.id); }
                    if (op.type() == OperationType.REMOVE_AT) unlink(n);
                }
                case GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST -> {
                    Node n = (op.type() == OperationType.GET_FIRST || op.type() == OperationType.REMOVE_FIRST) ? first : last;
                    result = Result.array("ELEMENT", Element.of(n.item), null, null);
                    if (op.type() == OperationType.REMOVE_FIRST || op.type() == OperationType.REMOVE_LAST) unlink(n);
                }
                case INDEX_OF, LAST_INDEX_OF, REMOVE_ELEMENT -> {
                    boolean reverse = op.type() == OperationType.LAST_INDEX_OF;
                    Node n = reverse ? last : first;
                    int index = reverse ? size - 1 : 0;
                    while (n != null) {
                        boolean equal = Objects.equals(input, n.item);
                        emit("ELEMENT_COMPARED", "search", "nodeId", n.id, "index", index, "equal", equal);
                        if (equal) break;
                        Node from = n; n = reverse ? n.prev : n.next;
                        emit("LINK_FOLLOWED", "traversal", "from", from.id, "to", id(n), "direction", reverse ? "prev" : "next");
                        index += reverse ? -1 : 1;
                    }
                    if (op.type() == OperationType.REMOVE_ELEMENT) {
                        if (n != null) unlink(n);
                        result = Result.array("BOOLEAN", null, n != null, null);
                    } else result = Result.array("INT", null, null, n == null ? -1 : index);
                }
                case CLEAR, RESET -> {
                    for (Node n = first; n != null;) { Node next = n.next; n.item = null; n.next = null; n.prev = null; n = next; }
                    first = last = null; size = 0;
                    emit(op.type() == OperationType.CLEAR ? "LIST_CLEARED" : "LIST_RESET", "mutation");
                    if (op.type() == OperationType.RESET) result = Result.array("RESET", null, null, null);
                }
                default -> throw new AssertionError(op.type());
            }
            emit("OPERATION_COMPLETED", "operation", "result", result);
            return new Trace<>(LinkedListSnapshot.SCHEMA_VERSION, "LINKED_LIST", op, result, before, List.copyOf(steps), snapshot());
        } finally { current = null; steps = null; }
    }
    @Override public Trace<LinkedListSnapshot> resetForScenario(Integer capacity) {
        if (capacity != null) throw new InputException("LIST_ARGUMENTS", "LinkedList не принимает capacity");
        return execute(Operation.array(OperationType.RESET, null, null, null));
    }
    private Node node(int index) {
        boolean forward = index < (size >> 1);
        Node n = forward ? first : last;
        int i = forward ? 0 : size - 1;
        while (i != index) {
            Node from = n; n = forward ? n.next : n.prev;
            emit("LINK_FOLLOWED", "traversal", "from", from.id, "to", n.id, "direction", forward ? "next" : "prev");
            i += forward ? 1 : -1;
        }
        return n;
    }
    private void linkBefore(Object value, Node successor) {
        Node predecessor = successor == null ? last : successor.prev;
        Node n = new Node(nextId++, value, predecessor, successor);
        if (predecessor == null) first = n; else predecessor.next = n;
        if (successor == null) last = n; else successor.prev = n;
        size++;
        emit("NODE_LINKED", "mutation", "nodeId", n.id);
    }
    private void unlink(Node n) {
        Node prev = n.prev, next = n.next;
        if (prev == null) first = next; else prev.next = next;
        if (next == null) last = prev; else next.prev = prev;
        n.item = null; n.prev = null; n.next = null; size--;
        emit("NODE_UNLINKED", "mutation", "nodeId", n.id);
    }
    private static Long id(Node n) { return n == null ? null : n.id; }
    private void emit(String event, String stage, Object... pairs) {
        Map<String, Object> details = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) details.put((String) pairs[i], pairs[i + 1]);
        steps.add(new Step<>(steps.size(), current, event, stage, event, Collections.unmodifiableMap(details), snapshot(event.equals("OPERATION_COMPLETED") ? "COMMITTED" : "WORKING")));
    }
    @Override public LinkedListSnapshot snapshot() { return snapshot("COMMITTED"); }
    private LinkedListSnapshot snapshot(String phase) {
        List<LinkedListSnapshot.Node> nodes = new ArrayList<>();
        for (Node n = first; n != null; n = n.next) nodes.add(new LinkedListSnapshot.Node(n.id, Element.of(n.item), id(n.prev), id(n.next)));
        return new LinkedListSnapshot("LINKED_LIST", phase, size, size, id(first), id(last), List.copyOf(nodes));
    }
}
