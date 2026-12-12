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

// Modified for Java Collections Visualizer, 2026-12-10 through 2026-12-11:
// Selected algorithms adapted with validation, node IDs, snapshots
// and semantic trace events.
// Original JCV contributions are covered by licenses/JCV_LINKING_EXCEPTION.txt.
// The OpenJDK Classpath Exception above also applies to those contributions.
package dev.collectionsviz.core.collections.linkedlist;

import dev.collectionsviz.core.engine.CollectionEngine;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.protocol.command.Result;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

import static dev.collectionsviz.core.protocol.command.OperationType.*;

/** Instrumented subset of OpenJDK jdk-21.0.5+11 LinkedList, serialized by the session store. */
public final class LinkedListEngine implements CollectionEngine<LinkedListSnapshot> {
    public static final int MAX_SIZE = 128;
    private static final String COLLECTION = CollectionType.LINKED_LIST.name();
    private static final String NODE_CONSTRUCTOR = "constructor";

    private static final class Node {
        final long id;
        Object item;
        Node prev;
        Node next;

        Node(long id) {
            this.id = id;
        }
    }

    private Node first;
    private Node last;
    private int size;
    private long nextId = 1;

    private enum Reference { FIRST, LAST, PREV, NEXT }

    // Traversal and header-only frames share the same immutable node versions.
    private List<LinkedListSnapshot.Node> topology = List.of();
    private LinkedHashMap<Long, LinkedListSnapshot.Node> workingNodes;
    private boolean changed;
    private Operation current;
    private List<Step<LinkedListSnapshot>> recording;

    public LinkedListEngine() {
        this(null);
    }

    public LinkedListEngine(Integer capacity) {
        requireDefaultConstructor(capacity);
    }

    private static void requireDefaultConstructor(Integer capacity) {
        if (capacity != null)
            throw new InputException("LINKED_INITIAL_CAPACITY", "У LinkedList нет начальной ёмкости");
    }

    @Override
    public Trace<LinkedListSnapshot> resetForScenario(Integer capacity) {
        requireDefaultConstructor(capacity);
        return execute(new Operation(RESET, null, null));
    }

    @Override
    public Trace<LinkedListSnapshot> execute(Operation op) {
        if (op == null || op.type() == null)
            throw new InputException("LINKED_OPERATION", "Укажите операцию LinkedList");
        if (op.key() != null || op.value() != null || op.minCapacity() != null)
            throw new InputException("LINKED_ARGUMENTS", "LinkedList использует index и element");
        boolean valued = switch (op.type()) {
            case ADD, ADD_AT, ADD_FIRST, ADD_LAST, SET_AT, REMOVE_OBJECT, INDEX_OF, LAST_INDEX_OF -> true;
            case GET_AT, REMOVE_AT, GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST, CLEAR, RESET -> false;
            default -> throw new InputException("LINKED_OPERATION", "Операция недоступна для LinkedList");
        };
        if (!valued && op.element() != null)
            throw new InputException("UNEXPECTED_ELEMENT", "Эта операция не принимает element");
        Object input = valued ? Element.parse(op.element()) : null;
        boolean indexed = switch (op.type()) {
            case ADD_AT, GET_AT, SET_AT, REMOVE_AT -> true;
            default -> false;
        };
        if (!indexed && op.index() != null)
            throw new InputException("UNEXPECTED_INDEX", "Эта операция не принимает index");
        if (indexed && (op.index() == null || op.index() < 0 ||
                op.index() > (op.type() == ADD_AT ? size : size - 1)))
            throw new InputException("INDEX_RANGE", "Индекс вне диапазона", "index", op.index(), "size", size);
        switch (op.type()) {
            case ADD, ADD_AT, ADD_FIRST, ADD_LAST -> {
                if (size == MAX_SIZE)
                    throw new InputException("SIZE_LIMIT", "Учебный лимит: " + MAX_SIZE + " элементов", "limit",
                            MAX_SIZE);
            }
            case GET_FIRST, GET_LAST, REMOVE_FIRST, REMOVE_LAST -> {
                if (size == 0) throw new InputException("LINKED_EMPTY", "Список пуст");
            }
            default -> { }
        }

        var before = snapshot();
        current = op;
        recording = new ArrayList<>();
        try {
            emit("OPERATION_STARTED", "operation", "Начало " + op.type());
            if (indexed) emit("INDEX_CHECKED", "index", "Индекс допустим", "index", op.index(), "size", size);
            var result = apply(op.type(), op.index(), input);
            if (changed) commitTopology();
            emit("OPERATION_COMPLETED", "operation", "Операция завершена", "result", result);
            return new Trace<>(LinkedListSnapshot.SCHEMA_VERSION, COLLECTION, op, result, before,
                    List.copyOf(recording), recording.getLast().snapshot());
        } finally {
            recording = null;
            current = null;
            workingNodes = null;
            changed = false;
        }
    }

    private Result apply(OperationType type, Integer index, Object item) {
        switch (type) {
            case ADD, ADD_LAST -> {
                linkLast(item);
                if (type == ADD) return Result.array("BOOLEAN", null, true, null);
            }
            case ADD_FIRST -> linkFirst(item);
            case ADD_AT -> {
                if (index == size) linkLast(item);
                else linkBefore(item, node(index));
            }
            case GET_AT -> { return read(node(index)); }
            case GET_FIRST -> { return read(start(false)); }
            case GET_LAST -> { return read(start(true)); }
            case SET_AT -> {
                var node = node(index);
                var result = read(node);
                writeItem(node, item);
                return result;
            }
            case REMOVE_AT -> { return unlink(node(index)); }
            case REMOVE_FIRST -> { return unlinkFirst(start(false)); }
            case REMOVE_LAST -> { return unlinkLast(start(true)); }
            case INDEX_OF, LAST_INDEX_OF, REMOVE_OBJECT -> { return search(type, item); }
            case CLEAR -> clear();
            case RESET -> {
                first = last = null;
                size = 0;
                topology = List.of();
                emit("LINKED_RESET", "mutation", "Создан пустой LinkedList");
                return Result.array("RESET", null, null, null);
            }
            default -> throw new AssertionError(type);
        }
        return Result.array("VOID", null, null, null);
    }

    private void linkFirst(Object item) {
        var old = first;
        var added = allocate(null, item, old);
        writeReference(null, Reference.FIRST, added);
        if (old == null) writeReference(null, Reference.LAST, added);
        else writeReference(old, Reference.PREV, added);
        writeSize(size + 1);
    }

    private void linkLast(Object item) {
        var old = last;
        var added = allocate(old, item, null);
        writeReference(null, Reference.LAST, added);
        if (old == null) writeReference(null, Reference.FIRST, added);
        else writeReference(old, Reference.NEXT, added);
        writeSize(size + 1);
    }

    private void linkBefore(Object item, Node successor) {
        var predecessor = successor.prev;
        var added = allocate(predecessor, item, successor);
        writeReference(successor, Reference.PREV, added);
        if (predecessor == null) writeReference(null, Reference.FIRST, added);
        else writeReference(predecessor, Reference.NEXT, added);
        writeSize(size + 1);
    }

    private Node allocate(Node prev, Object item, Node next) {
        var node = new Node(nextId++);
        recordNode(node);
        emit("LINKED_NODE_CREATED", NODE_CONSTRUCTOR, "Выделен узел с полями null",
                "nodeId", node.id, "successorId", id(next));
        // OpenJDK Node assigns these fields in this order before publishing the node.
        writeItem(node, item, NODE_CONSTRUCTOR);
        writeReference(node, Reference.NEXT, next, NODE_CONSTRUCTOR);
        writeReference(node, Reference.PREV, prev, NODE_CONSTRUCTOR);
        return node;
    }

    private Result unlinkFirst(Node node) {
        var element = Element.of(node.item);
        var next = node.next;
        writeItem(node, null);
        writeReference(node, Reference.NEXT, null);
        writeReference(null, Reference.FIRST, next);
        if (next == null) writeReference(null, Reference.LAST, null);
        else writeReference(next, Reference.PREV, null);
        writeSize(size - 1);
        return Result.array("ELEMENT", element, null, null);
    }

    private Result unlinkLast(Node node) {
        var element = Element.of(node.item);
        var prev = node.prev;
        writeItem(node, null);
        writeReference(node, Reference.PREV, null);
        writeReference(null, Reference.LAST, prev);
        if (prev == null) writeReference(null, Reference.FIRST, null);
        else writeReference(prev, Reference.NEXT, null);
        writeSize(size - 1);
        return Result.array("ELEMENT", element, null, null);
    }

    private Result unlink(Node node) {
        var element = Element.of(node.item);
        var prev = node.prev;
        var next = node.next;
        if (prev == null) writeReference(null, Reference.FIRST, next);
        else {
            writeReference(prev, Reference.NEXT, next);
            writeReference(node, Reference.PREV, null);
        }
        if (next == null) writeReference(null, Reference.LAST, prev);
        else {
            writeReference(next, Reference.PREV, prev);
            writeReference(node, Reference.NEXT, null);
        }
        writeItem(node, null);
        writeSize(size - 1);
        return Result.array("ELEMENT", element, null, null);
    }

    private void clear() {
        for (Node node = start(false); node != null;) {
            var next = node.next;
            followed(node, next, false);
            writeItem(node, null);
            writeReference(node, Reference.NEXT, null);
            writeReference(node, Reference.PREV, null);
            node = next;
        }
        writeReference(null, Reference.LAST, null);
        writeReference(null, Reference.FIRST, null);
        writeSize(0);
    }

    private void writeReference(Node owner, Reference field, Node target) {
        writeReference(owner, field, target, "mutation");
    }

    private void writeReference(Node owner, Reference field, Node target, String stage) {
        var previous = switch (field) {
            case FIRST -> first;
            case LAST -> last;
            case PREV -> owner.prev;
            case NEXT -> owner.next;
        };
        if (previous == target) return;
        switch (field) {
            case FIRST -> first = target;
            case LAST -> last = target;
            case PREV -> owner.prev = target;
            case NEXT -> owner.next = target;
        }
        changed = true;
        if (owner != null) recordNode(owner);
        emit("LINKED_REFERENCE_WRITTEN", stage, "Изменена ссылка",
                "nodeId", id(owner), "field", field.name().toLowerCase(java.util.Locale.ROOT),
                "previousTargetId", id(previous), "targetId", id(target));
    }

    private void writeItem(Node node, Object item) {
        writeItem(node, item, "mutation");
    }

    private void writeItem(Node node, Object item, String stage) {
        var old = node.item;
        node.item = item;
        if (Objects.equals(old, item)) return;
        recordNode(node);
        emit("LINKED_ITEM_WRITTEN", stage, "Изменено значение узла", "nodeId", node.id,
                "previousElement", Element.of(old), "element", Element.of(item));
    }

    private void writeSize(int value) {
        int old = size;
        if (old == value) return;
        size = value;
        changed = true;
        emit("LINKED_SIZE_WRITTEN", "mutation", "Изменён размер списка", "previousSize", old, "size", size);
    }

    private Node node(int index) {
        boolean backwards = index >= (size >> 1);
        var node = start(backwards);
        for (int i = backwards ? size - 1 : 0; i != index; i += backwards ? -1 : 1)
            node = hop(node, backwards);
        return node;
    }

    private Result search(OperationType type, Object item) {
        boolean backwards = type == LAST_INDEX_OF;
        int index = backwards ? size - 1 : 0;
        for (Node node = start(backwards); node != null; node = hop(node, backwards)) {
            boolean equal = item == null ? node.item == null : item.equals(node.item);
            emit("LINKED_COMPARED", "search", "Сравнение элемента", "nodeId", node.id, "index", index,
                    "element", Element.of(node.item), "equal", equal);
            if (equal) {
                if (type == REMOVE_OBJECT) {
                    unlink(node);
                    return new Result(true, null, null, "BOOLEAN", null, true, null);
                }
                return Result.array("INT", null, null, index);
            }
            index += backwards ? -1 : 1;
        }
        return type == REMOVE_OBJECT ? Result.array("BOOLEAN", null, false, null)
                : Result.array("INT", null, null, -1);
    }

    private Result read(Node node) {
        var element = Element.of(node.item);
        emit("LINKED_READ", "index", "Прочитано значение узла", "nodeId", node.id, "element", element);
        return Result.array("ELEMENT", element, null, null);
    }

    private Node start(boolean backwards) {
        var node = backwards ? last : first;
        emit("LINKED_START", "traversal", "Чтение ссылки на конец списка",
                "endpoint", backwards ? "last" : "first", "nodeId", id(node));
        return node;
    }

    private Node hop(Node node, boolean backwards) {
        var target = backwards ? node.prev : node.next;
        followed(node, target, backwards);
        return target;
    }

    private void followed(Node node, Node target, boolean backwards) {
        emit("LINKED_HOP", "traversal", "Переход по ссылке", "fromNodeId", node.id, "nodeId", id(target),
                "direction", backwards ? "prev" : "next");
    }

    private void recordNode(Node node) {
        nodeVersions().put(node.id, new LinkedListSnapshot.Node(node.id, Element.of(node.item), id(node.prev),
                id(node.next)));
        topology = List.copyOf(workingNodes.values());
        changed = true;
    }

    private LinkedHashMap<Long, LinkedListSnapshot.Node> nodeVersions() {
        if (workingNodes == null) {
            workingNodes = new LinkedHashMap<>();
            for (var entry : topology) workingNodes.put(entry.id(), entry);
        }
        return workingNodes;
    }

    private void commitTopology() {
        if (size < 0 || size > MAX_SIZE) throw new IllegalStateException("Invalid LinkedList size");
        var versions = nodeVersions();
        var nodes = new ArrayList<LinkedListSnapshot.Node>(size);
        var seen = new HashSet<Long>();
        Node previous = null;
        for (Node node = first; node != null; node = node.next) {
            if (node.prev != previous || !seen.add(node.id))
                throw new IllegalStateException("Invalid LinkedList chain");
            var version = versions.get(node.id);
            nodes.add(version);
            previous = node;
        }
        if (previous != last || nodes.size() != size)
            throw new IllegalStateException("Invalid LinkedList endpoints or size");
        // Nodes outside the final chain were recorded for the working trace only.
        if (!topology.equals(nodes)) topology = List.copyOf(nodes);
    }

    private void emit(String event, String stage, String message, Object... pairs) {
        var details = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) details.put((String) pairs[i], pairs[i + 1]);
        recording.add(new Step<>(recording.size(), current, event, stage, message, Collections.unmodifiableMap(details),
                state(event.equals("OPERATION_COMPLETED") ? "COMMITTED" : "WORKING")));
    }

    private static Long id(Node node) {
        return node == null ? null : node.id;
    }

    private LinkedListSnapshot state(String phase) {
        return new LinkedListSnapshot(COLLECTION, phase, size, id(first), id(last), topology);
    }

    @Override
    public LinkedListSnapshot snapshot() {
        return state("COMMITTED");
    }
}
