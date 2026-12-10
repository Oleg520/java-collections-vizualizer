/*
 * Copyright (c) 1997, 2023, Oracle and/or its affiliates. All rights reserved.
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS FILE HEADER.
 *
 * This code is free software; you can redistribute it and/or modify it
 * under the terms of the GNU General Public License version 2 only, as
 * published by the Free Software Foundation.  Oracle designates this
 * particular file as subject to the "Classpath" exception as provided
 * by Oracle in the LICENSE file that accompanied this code.
 *
 * This code is distributed in the hope that it will be useful, but WITHOUT
 * ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or
 * FITNESS FOR A PARTICULAR PURPOSE.  See the GNU General Public License
 * version 2 for more details (a copy is included in the LICENSE file that
 * accompanied this code).
 *
 * You should have received a copy of the GNU General Public License version
 * 2 along with this work; if not, write to the Free Software Foundation,
 * Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301 USA.
 *
 * Please contact Oracle, 500 Oracle Parkway, Redwood Shores, CA 94065 USA
 * or visit www.oracle.com if you need additional information or have any
 * questions.
 */

package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.engine.CollectionEngine;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.ElementType;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.protocol.command.Result;

import java.util.*;

/** Instrumented subset of OpenJDK 21 LinkedList algorithms. */
public final class LinkedListEngine implements CollectionEngine<LinkedListSnapshot> {
    public static final int MAX_SIZE = 128;
    private static final int MAX_VALUE_LENGTH = 128;

    private static final class Node {
        final long id;
        Object item;
        Node prev;
        Node next;

        Node(long id, Object item) {
            this.id = id;
            this.item = item;
        }
    }

    private Node first;
    private Node last;
    private int size;
    private long nextId = 1;
    private Operation current;
    private List<Step<LinkedListSnapshot>> recording;

    public LinkedListEngine() {
    }

    public LinkedListEngine(Integer capacity) {
        if (capacity != null)
            throw new InputException("LINKED_LIST_ARGUMENTS", "LinkedList не принимает capacity");
    }

    private static Object value(Element element) {
        if (element == null || element.type() == null)
            throw new InputException("ELEMENT_TYPE_REQUIRED", "Укажите element с типом STRING, INTEGER или NULL");
        if (element.type() == ElementType.NULL) {
            if (element.value() != null)
                throw new InputException("NULL_ELEMENT_VALUE", "NULL не имеет значения");
            return null;
        }
        if (element.value() == null || element.value().length() > MAX_VALUE_LENGTH)
            throw new InputException("VALUE_LENGTH", "Значение: до " + MAX_VALUE_LENGTH + " символов", "limit",
                    MAX_VALUE_LENGTH);
        if (element.type() == ElementType.STRING)
            return element.value();
        try {
            return Integer.valueOf(element.value());
        } catch (NumberFormatException e) {
            throw new InputException("INTEGER_RANGE", "Integer: целое число от −2147483648 до 2147483647");
        }
    }

    @Override
    public Trace<LinkedListSnapshot> execute(Operation operation) {
        return executeOperation(operation);
    }

    @Override
    public Trace<LinkedListSnapshot> resetForScenario(Integer capacity) {
        if (capacity != null)
            throw new InputException("LINKED_LIST_ARGUMENTS", "LinkedList не принимает capacity");
        return executeOperation(new Operation(OperationType.RESET, null, null));
    }

    private Trace<LinkedListSnapshot> executeOperation(Operation operation) {
        if (operation == null || operation.type() == null)
            throw new InputException("LINKED_LIST_OPERATION", "Укажите операцию LinkedList");
        if (operation.key() != null || operation.value() != null || operation.minCapacity() != null)
            throw new InputException("LINKED_LIST_ARGUMENTS", "LinkedList использует index и element");

        OperationType type = operation.type();
        boolean hasElement = switch (type) {
            case ADD, ADD_AT, SET_AT, INDEX_OF, LAST_INDEX_OF, REMOVE_VALUE, ADD_FIRST, ADD_LAST -> true;
            default -> false;
        };
        boolean hasIndex = switch (type) {
            case ADD_AT, GET_AT, SET_AT, REMOVE_AT -> true;
            default -> false;
        };
        Object input = hasElement ? value(operation.element()) : null;
        if (!hasElement && operation.element() != null)
            throw new InputException("UNEXPECTED_ELEMENT", "Эта операция не принимает element");
        if (hasIndex != (operation.index() != null))
            throw new InputException("UNEXPECTED_INDEX", "Эта операция принимает index");
        if (hasIndex && (operation.index() < 0
                || operation.index() > (type == OperationType.ADD_AT ? size : size - 1)))
            throw new InputException("INDEX_RANGE",
                    "Индекс вне диапазона: " + operation.index() + "; size = " + size,
                    "index", operation.index(), "size", size);

        boolean adds = switch (type) {
            case ADD, ADD_AT, ADD_FIRST, ADD_LAST -> true;
            default -> false;
        };
        if (adds && size == MAX_SIZE)
            throw new InputException("SIZE_LIMIT", "Учебный лимит: " + MAX_SIZE + " узлов", "limit", MAX_SIZE);
        boolean usesEndpoint = switch (type) {
            case GET_FIRST, REMOVE_FIRST, GET_LAST, REMOVE_LAST -> true;
            default -> false;
        };
        if (usesEndpoint && size == 0)
            throw new InputException("NO_SUCH_ELEMENT", "Список пуст");

        LinkedListSnapshot before = snapshot();
        current = operation;
        recording = new ArrayList<>();
        Result result = Result.array("VOID", null, null, null);
        try {
            emit("OPERATION_STARTED", "operation", "Начало " + type, "size", size);
            switch (type) {
                case ADD -> {
                    linkLast(input);
                    result = Result.array("BOOLEAN", null, true, null);
                }
                case ADD_LAST -> linkLast(input);
                case ADD_FIRST -> linkFirst(input);
                case ADD_AT -> {
                    int index = operation.index();
                    checkPositionIndex(index);
                    Node successor = index == size ? null : node(index);
                    if (index == size)
                        emit("INDEX_CHECKED", "index", "Индекс допустим", "index", index, "size", size);
                    linkBefore(input, successor, index);
                }
                case GET_AT -> result = elementResult(node(operation.index()).item);
                case SET_AT -> {
                    Node node = node(operation.index());
                    Object old = node.item;
                    node.item = input;
                    emit("ELEMENT_REPLACED", "mutation", "Значение узла заменено; идентичность узла сохранена",
                            "nodeId", node.id, "index", operation.index(), "element", Element.of(node.item));
                    result = elementResult(old);
                }
                case REMOVE_AT -> {
                    Node node = node(operation.index());
                    result = elementResult(node.item);
                    unlink(node, operation.index());
                }
                case REMOVE_VALUE -> result = removeValue(input);
                case INDEX_OF, LAST_INDEX_OF -> result = search(input, type == OperationType.LAST_INDEX_OF);
                case GET_FIRST -> result = elementResult(first.item);
                case GET_LAST -> result = elementResult(last.item);
                case REMOVE_FIRST -> {
                    result = elementResult(first.item);
                    unlinkFirst();
                }
                case REMOVE_LAST -> {
                    result = elementResult(last.item);
                    unlinkLast();
                }
                case CLEAR -> clear();
                case RESET -> {
                    first = last = null;
                    size = 0;
                    emit("LINKED_LIST_RESET", "operation", "Создан пустой LinkedList");
                    result = Result.array("RESET", null, null, null);
                }
                default -> throw new InputException("LINKED_LIST_OPERATION", "Операция недоступна для LinkedList");
            }
            emit("OPERATION_COMPLETED", "operation", "Операция завершена; состояние зафиксировано", "result", result);
            return new Trace<>(LinkedListSnapshot.SCHEMA_VERSION, "LINKED_LIST", operation, result, before,
                    List.copyOf(recording), snapshot());
        } finally {
            recording = null;
            current = null;
        }
    }

    private Result removeValue(Object target) {
        int index = 0;
        boolean removed = false;
        for (Node node = first; node != null;) {
            if (compare(target, node, index)) {
                unlink(node, index);
                removed = true;
                break;
            }
            if (node.next != null)
                node = traverse(node, true, ++index);
            else
                node = null;
        }
        return new Result(removed, null, null, "BOOLEAN", null, removed, null);
    }

    private Result search(Object target, boolean reverse) {
        int found = -1;
        if (reverse) {
            int index = size - 1;
            for (Node node = last; node != null;) {
                if (compare(target, node, index)) {
                    found = index;
                    break;
                }
                if (node.prev != null)
                    node = traverse(node, false, --index);
                else
                    node = null;
            }
        } else {
            int index = 0;
            for (Node node = first; node != null;) {
                if (compare(target, node, index)) {
                    found = index;
                    break;
                }
                if (node.next != null)
                    node = traverse(node, true, ++index);
                else
                    node = null;
            }
        }
        String event = found < 0 ? "ELEMENT_NOT_FOUND" : "ELEMENT_FOUND";
        String message = found < 0 ? "Значение не найдено: −1" : "Совпадение найдено";
        emit(event, "search", message, "index", found);
        return Result.array("INT", null, null, found);
    }

    private void clear() {
        Node node = first;
        int remaining = size;
        int index = 0;
        while (node != null) {
            Node next = node.next;
            if (next != null)
                emitWithSnapshot("LINK_TRAVERSED", "traversal", "clear перешёл по ссылке next",
                        snapshotFrom(node, remaining, "WORKING"), "direction", "next",
                        "fromNodeId", node.id, "nodeId", next.id, "index", index + 1);
            Object item = node.item;
            long nodeId = node.id;
            node.item = null;
            node.next = null;
            node.prev = null;
            remaining--;
            emitWithSnapshot("NODE_REMOVED", "mutation", "Узел отсоединён при clear",
                    snapshotFrom(next, remaining, "WORKING"), "nodeId", nodeId,
                    "index", 0, "element", Element.of(item));
            node = next;
            index++;
        }
        first = last = null;
        size = 0;
        emit("LIST_CLEARED", "mutation", "Все узлы отсоединены");
    }

    private static Result elementResult(Object value) {
        return new Result(true, null, null, "ELEMENT", Element.of(value), null, null);
    }

    private static boolean equal(Object target, Object item) {
        return target == null ? item == null : target.equals(item);
    }

    private boolean compare(Object target, Node node, int index) {
        boolean equal = equal(target, node.item);
        emit("ELEMENT_COMPARED", "search", "Сравнение элемента через null или equals",
                "nodeId", node.id, "index", index, "equal", equal);
        return equal;
    }

    private void checkPositionIndex(int index) {
        if (index < 0 || index > size)
            throw new IndexOutOfBoundsException();
    }

    private void linkFirst(Object item) {
        Node oldFirst = first;
        Node node = new Node(nextId++, item);
        first = node;
        if (oldFirst == null)
            last = node;
        else {
            node.next = oldFirst;
            oldFirst.prev = node;
        }
        size++;
        emit("NODE_INSERTED", "mutation", "Узел добавлен в начало", "nodeId", node.id, "index", 0);
    }

    private void linkLast(Object item) {
        Node oldLast = last;
        Node node = new Node(nextId++, item);
        last = node;
        if (oldLast == null)
            first = node;
        else {
            node.prev = oldLast;
            oldLast.next = node;
        }
        size++;
        emit("NODE_INSERTED", "mutation", "Узел добавлен в конец", "nodeId", node.id, "index", size - 1);
    }

    private void linkBefore(Object item, Node successor, int index) {
        Node predecessor = successor == null ? last : successor.prev;
        Node node = new Node(nextId++, item);
        node.next = successor;
        node.prev = predecessor;
        if (predecessor == null)
            first = node;
        else
            predecessor.next = node;
        if (successor == null)
            last = node;
        else
            successor.prev = node;
        size++;
        emit("NODE_INSERTED", "mutation", "Узел вставлен; соседние ссылки согласованно обновлены",
                "nodeId", node.id, "index", index);
    }

    private void unlinkFirst() {
        unlink(first, 0);
    }

    private void unlinkLast() {
        unlink(last, size - 1);
    }

    private void unlink(Node node, int index) {
        Object item = node.item;
        Node predecessor = node.prev;
        Node successor = node.next;
        if (predecessor == null)
            first = successor;
        else
            predecessor.next = successor;
        if (successor == null)
            last = predecessor;
        else
            successor.prev = predecessor;
        node.item = null;
        node.prev = node.next = null;
        size--;
        emit("NODE_REMOVED", "mutation", "Узел удалён; соседние ссылки согласованно обновлены",
                "nodeId", node.id, "index", index, "element", Element.of(item));
    }

    /** OpenJDK 21 LinkedList.node: traverse from the nearer endpoint. */
    private Node node(int index) {
        emit("INDEX_CHECKED", "index", "Индекс допустим", "index", index, "size", size);
        if (index < (size >> 1)) {
            Node node = first;
            for (int i = 0; i < index; i++) {
                Node from = node;
                node = node.next;
                emit("LINK_TRAVERSED", "traversal", "Переход по ссылке next",
                        "direction", "next", "fromNodeId", from.id, "nodeId", node.id, "index", i + 1);
            }
            return node;
        }
        Node node = last;
        for (int i = size - 1; i > index; i--) {
            Node from = node;
            node = node.prev;
            emit("LINK_TRAVERSED", "traversal", "Переход по ссылке prev",
                    "direction", "prev", "fromNodeId", from.id, "nodeId", node.id, "index", i - 1);
        }
        return node;
    }

    private Node traverse(Node from, boolean next, int index) {
        Node target = next ? from.next : from.prev;
        emit("LINK_TRAVERSED", "traversal", "Переход по ссылке " + (next ? "next" : "prev"),
                "direction", next ? "next" : "prev", "fromNodeId", from.id, "nodeId", target.id,
                "index", index);
        return target;
    }

    private void emit(String event, String stage, String message, Object... pairs) {
        LinkedListSnapshot snapshot = snapshot(event.equals("OPERATION_COMPLETED") ? "COMMITTED" : "WORKING");
        emitWithSnapshot(event, stage, message, snapshot, pairs);
    }

    @Override
    public LinkedListSnapshot snapshot() {
        return snapshotFrom(first, size, "COMMITTED");
    }

    private LinkedListSnapshot snapshot(String phase) {
        return snapshotFrom(first, size, phase);
    }

    private LinkedListSnapshot snapshotFrom(Node head, int length, String phase) {
        var nodes = new ArrayList<LinkedNode>(length);
        for (Node node = head; node != null; node = node.next) {
            Long prevId = node == head || node.prev == null ? null : node.prev.id;
            Long nextId = node.next == null ? null : node.next.id;
            nodes.add(new LinkedNode(node.id, Element.of(node.item), prevId, nextId));
        }
        Long firstId = head == null ? null : head.id;
        Long lastId = length == 0 ? null : last.id;
        return new LinkedListSnapshot("LINKED_LIST", phase, length, MAX_SIZE, firstId, lastId, nodes);
    }

    private void emitWithSnapshot(String event, String stage, String message, LinkedListSnapshot snapshot,
                                  Object... pairs) {
        var details = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2)
            details.put((String) pairs[i], pairs[i + 1]);
        recording.add(new Step<>(recording.size(), current, event, stage, message,
                Collections.unmodifiableMap(details), snapshot));
    }
}
