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
import dev.collectionsviz.core.protocol.*;
import dev.collectionsviz.core.protocol.command.*;
import dev.collectionsviz.core.collections.linkedlist.LinkedListSnapshot.NodeView;

import java.util.*;

/** OpenJDK 21 linked nodes with session-local physical IDs and immutable trace frames. */
public final class LinkedListEngine implements CollectionEngine<LinkedListSnapshot> {
    public static final int MAX_SIZE = 128;
    private static final String COLLECTION = "LINKED_LIST";
    private Node first, last;
    private int size;
    private long nextId = 1;
    private List<NodeView> views;
    private Operation current;
    private List<Step<LinkedListSnapshot>> steps;

    private static final class Node {
        final long id;
        Node prev, next;
        Object item;

        Node(long id, Node prev, Object item, Node next) {
            this.id = id;
            this.prev = prev;
            this.item = item;
            this.next = next;
        }

        NodeView view() {
            return new NodeView(id, Element.of(item), id(prev), id(next));
        }
    }

    public LinkedListEngine(Integer capacity) {
        requireDefault(capacity);
    }

    private static void requireDefault(Integer capacity) {
        if (capacity != null)
            throw new InputException("LINKED_CAPACITY", "У LinkedList нет начальной ёмкости");
    }

    @Override
    public Trace<LinkedListSnapshot> resetForScenario(Integer capacity) {
        requireDefault(capacity);
        return execute(new Operation(OperationType.RESET, null, null));
    }

    private static Long id(Node node) {
        return node == null ? null : node.id;
    }

    @Override
    public LinkedListSnapshot snapshot() {
        return snapshot("COMMITTED");
    }

    private LinkedListSnapshot snapshot(String phase) {
        if (views == null) {
            var nodes = new ArrayList<NodeView>(size);
            for (Node x = first; x != null; x = x.next) nodes.add(x.view());
            views = List.copyOf(nodes);
        }
        return new LinkedListSnapshot(COLLECTION, phase, size, id(first), id(last), views);
    }

    @Override
    public Trace<LinkedListSnapshot> execute(Operation op) {
        if (op == null || op.type() == null)
            throw new InputException("LINKED_OPERATION", "Укажите операцию LinkedList");
        if (op.key() != null || op.value() != null || op.minCapacity() != null)
            throw new InputException("LINKED_ARGUMENTS", "LinkedList принимает только index и element");
        Object value = switch (op.type()) {
            case ADD, ADD_AT, SET_AT, ADD_FIRST, ADD_LAST, REMOVE_ELEMENT, INDEX_OF, LAST_INDEX_OF ->
                    Element.requireValue(op.element());
            case GET_AT, REMOVE_AT, GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST, CLEAR, RESET -> {
                if (op.element() != null)
                    throw new InputException("UNEXPECTED_ELEMENT", "Эта операция не принимает element");
                yield null;
            }
            default -> throw new InputException("LINKED_OPERATION", "Операция недоступна для LinkedList");
        };
        switch (op.type()) {
            case ADD_AT, GET_AT, SET_AT, REMOVE_AT -> {
                if (op.index() == null || op.index() < 0 || op.index() > (op.type() == OperationType.ADD_AT ? size : size - 1))
                    throw new InputException("INDEX_RANGE", "Индекс вне диапазона", "index", op.index(), "size", size);
            }
            default -> {
                if (op.index() != null)
                    throw new InputException("UNEXPECTED_INDEX", "Эта операция не принимает index");
            }
        }
        if (size == MAX_SIZE && switch (op.type()) {
            case ADD, ADD_AT, ADD_FIRST, ADD_LAST -> true;
            default -> false;
        }) throw new InputException("SIZE_LIMIT", "Достигнут лимит узлов", "limit", MAX_SIZE);

        var before = snapshot();
        current = op;
        steps = new ArrayList<>();
        try {
            emit("OPERATION_STARTED", "operation", "Начало операции");
            Result result = Result.array("VOID", null, null, null);
            switch (op.type()) {
                case ADD, ADD_AT, ADD_FIRST, ADD_LAST -> {
                    Node succ = switch (op.type()) {
                        case ADD_FIRST -> first;
                        case ADD_AT -> op.index() == size ? null : node(op.index());
                        default -> null;
                    };
                    link(succ, value);
                    if (op.type() == OperationType.ADD) result = Result.array("BOOLEAN", null, true, null);
                }
                case GET_AT, SET_AT, REMOVE_AT, GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST -> {
                    Node x = switch (op.type()) {
                        case GET_FIRST, REMOVE_FIRST -> first;
                        case GET_LAST, REMOVE_LAST -> last;
                        default -> node(op.index());
                    };
                    if (x == null) throw new InputException("LINKED_EMPTY", "Список пуст (NoSuchElementException)");
                    result = Result.array("ELEMENT", Element.of(x.item), null, null);
                    emit("ITEM_READ", "index", "Прочитано значение узла", "nodeId", x.id);
                    switch (op.type()) {
                        case SET_AT -> {
                            x.item = value;
                            views = null;
                            emit("ITEM_REPLACED", "mutation", "Заменено значение узла", "nodeId", x.id);
                        }
                        case REMOVE_AT, REMOVE_FIRST, REMOVE_LAST -> unlink(x);
                        default -> { }
                    }
                }
                case REMOVE_ELEMENT, INDEX_OF, LAST_INDEX_OF -> result = search(op.type(), value);
                case CLEAR -> clear();
                case RESET -> {
                    first = last = null;
                    size = 0;
                    views = null;
                    emit("LINKED_RESET", "operation", "Создан пустой список");
                    result = Result.array("RESET", null, null, null);
                }
                default -> throw new AssertionError(op.type());
            }
            emit("OPERATION_COMPLETED", "operation", "Операция завершена", "result", result);
            return new Trace<>(LinkedListSnapshot.SCHEMA_VERSION, COLLECTION, op, result, before,
                    List.copyOf(steps), snapshot());
        } finally {
            steps = null;
            current = null;
        }
    }

    private Node node(int index) {
        boolean forward = index < (size >> 1);
        Node x = forward ? first : last;
        int i = forward ? 0 : size - 1;
        start(x, forward);
        while (i != index) {
            x = hop(x, forward);
            i += forward ? 1 : -1;
        }
        return x;
    }

    private void start(Node x, boolean forward) {
        emit("LINK_START", "search", "Выбран конец списка", "direction", forward ? "next" : "prev", "nodeId", id(x));
    }

    private Node hop(Node from, boolean forward) {
        Node to = forward ? from.next : from.prev;
        followed(from, to, forward);
        return to;
    }

    private void followed(Node from, Node to, boolean forward) {
        emit("LINK_FOLLOWED", "search", "Переход по ссылке", "direction", forward ? "next" : "prev",
                "fromId", from.id, "nodeId", id(to));
    }

    private Result search(OperationType type, Object value) {
        boolean forward = type != OperationType.LAST_INDEX_OF;
        int i = forward ? 0 : size - 1;
        Node x = forward ? first : last;
        start(x, forward);
        while (x != null) {
            boolean equal = value == null ? x.item == null : value.equals(x.item);
            emit("ITEM_COMPARED", "search", "Сравнение с элементом", "nodeId", x.id, "index", i, "equal", equal);
            if (equal) {
                if (type != OperationType.REMOVE_ELEMENT) return Result.array("INT", null, null, i);
                unlink(x);
                return Result.array("BOOLEAN", null, true, null);
            }
            x = hop(x, forward);
            i += forward ? 1 : -1;
        }
        return type == OperationType.REMOVE_ELEMENT ? Result.array("BOOLEAN", null, false, null)
                : Result.array("INT", null, null, -1);
    }

    private void link(Node succ, Object value) {
        Node pred = succ == null ? last : succ.prev;
        Node x = new Node(nextId++, pred, value, succ);
        if (pred == null) first = x;
        else pred.next = x;
        if (succ == null) last = x;
        else succ.prev = x;
        size++;
        views = null;
        emit("NODE_LINKED", "mutation", "Присоединён новый узел", "nodeId", x.id, "prev", id(pred), "next", id(succ));
    }

    private void unlink(Node x) {
        Node pred = x.prev, succ = x.next;
        if (pred == null) first = succ;
        else pred.next = succ;
        if (succ == null) last = pred;
        else succ.prev = pred;
        x.item = null;
        x.prev = x.next = null;
        size--;
        views = null;
        emit("NODE_UNLINKED", "mutation", "Узел отсоединён", "removedId", x.id, "prev", id(pred), "next", id(succ));
    }

    private void clear() {
        // Keep the original display order while OpenJDK clears the physical links in place.
        var order = new ArrayList<>(views);
        int index = 0;
        Node x = first;
        while (x != null) {
            Node next = x.next;
            x.item = null;
            x.next = x.prev = null;
            order.set(index++, x.view());
            views = List.copyOf(order);
            emit("NODE_CLEARED", "mutation", "Очищены item, prev и next", "nodeId", x.id);
            followed(x, next, true);
            x = next;
        }
        first = last = null;
        size = 0;
        views = List.of();
        emit("LINKED_CLEARED", "mutation", "Очищены first и last");
    }

    private void emit(String event, String stage, String message, Object... pairs) {
        var details = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) details.put((String) pairs[i], pairs[i + 1]);
        var phase = event.equals("OPERATION_COMPLETED") ? "COMMITTED" : "WORKING";
        steps.add(new Step<>(steps.size(), current, event, stage, message, Collections.unmodifiableMap(details),
                snapshot(phase)));
    }
}
