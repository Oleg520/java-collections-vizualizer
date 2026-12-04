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

package dev.collectionsviz.core.collections.arraylist;

import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.protocol.command.Result;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.ElementType;
import dev.collectionsviz.core.engine.CollectionEngine;

import java.util.*;

/**
 * Instrumented subset adapted from OpenJDK jdk-21.0.5+11 ArrayList.
 * Occurrence IDs are a parallel teaching overlay; elementData holds actual Java values.
 * Session locking serializes access. Validation precedes all mutation and ID allocation.
 */
public final class ArrayListEngine implements CollectionEngine<ArrayListSnapshot> {
    // OpenJDK allocation rule; independent of the teaching resource limits below.
    private static final int DEFAULT_CAPACITY = 10;
    // Teaching limits, not java.util.ArrayList constraints.
    public static final int MAX_SIZE = 128, MAX_CAPACITY = 256;
    private static final int MAX_VALUE_LENGTH = 128;
    private final Integer initialCapacity;
    private Object[] elementData;
    private long[] ids;
    private int size;
    private boolean defaultEmpty;
    private long nextId = 1, nextBufferId = 1, bufferId;
    private Object[] pending;
    private long[] pendingIds;
    private long pendingId;
    private Operation current;
    private List<Step<ArrayListSnapshot>> recording;

    public ArrayListEngine() {
        this(null);
    }

    public ArrayListEngine(Integer capacity) {
        initialCapacity = capacity;
        fresh(capacity);
    }

    private void fresh(Integer capacity) {
        if (capacity != null && (capacity < 0 || capacity > MAX_CAPACITY))
            throw new InputException("ARRAY_INITIAL_CAPACITY",
                    "Начальная ёмкость: 0.." + MAX_CAPACITY + "; отсутствие — default constructor", "limit",
                    MAX_CAPACITY);
        defaultEmpty = capacity == null;
        elementData = new Object[capacity == null ? 0 : capacity];
        ids = new long[elementData.length];
        // Zero denotes an empty buffer without a physical allocation. Allocated IDs start at one.
        bufferId = elementData.length == 0 ? 0 : nextBufferId++;
        size = 0;
    }

    private static Object value(Element element) {
        if (element == null || element.type() == null)
            throw new InputException("ELEMENT_TYPE_REQUIRED", "Укажите element с типом STRING, INTEGER или NULL");
        if (element.type() == ElementType.NULL) {
            if (element.value() != null) throw new InputException("NULL_ELEMENT_VALUE", "NULL не имеет значения");
            return null;
        }
        if (element.value() == null || element.value().length() > MAX_VALUE_LENGTH)
            throw new InputException("VALUE_LENGTH", "Значение: до " + MAX_VALUE_LENGTH + " символов", "limit",
                    MAX_VALUE_LENGTH);
        if (element.type() == ElementType.STRING) return element.value();
        try {
            return Integer.valueOf(element.value());
        } catch (NumberFormatException e) {
            throw new InputException("INTEGER_RANGE", "Integer: целое число от −2147483648 до 2147483647");
        }
    }

    private int grownCapacity(int minimum) {
        // Within the demo bounds this is ArraysSupport.newLength's non-overflow branch.
        long length = defaultEmpty ? Math.max(DEFAULT_CAPACITY, minimum)
                : (long) elementData.length + Math.max(minimum - elementData.length, elementData.length >> 1);
        if (length > MAX_CAPACITY)
            throw new InputException("CAPACITY_LIMIT",
                    "Учебный лимит capacity: " + MAX_CAPACITY + "; вычисленный рост: " + length, "limit", MAX_CAPACITY,
                    "capacity", length);
        return (int) length;
    }

    @Override
    public Trace<ArrayListSnapshot> execute(Operation op) {
        return execute(op, initialCapacity, true);
    }

    @Override
    public void executeUnrecorded(Operation operation) {
        execute(operation, initialCapacity, false);
    }

    @Override
    public Trace<ArrayListSnapshot> resetForScenario(Integer capacity, boolean capture) {
        return execute(new Operation(OperationType.RESET, null, null), capacity, capture);
    }

    private Trace<ArrayListSnapshot> execute(Operation op, Integer resetCapacity, boolean capture) {
        if (op == null || op.type() == null) throw new InputException("ARRAY_OPERATION", "Укажите операцию ArrayList");
        if (op.key() != null || op.value() != null)
            throw new InputException("ARRAY_ARGUMENTS", "ArrayList использует index и element, а не key/value");
        Object input = null;
        switch (op.type()) {
            case ADD, ADD_AT, SET_AT, INDEX_OF -> input = value(op.element());
            case GET_AT, REMOVE_AT, CLEAR, RESET, ENSURE_CAPACITY, TRIM_TO_SIZE -> {
                if (op.element() != null)
                    throw new InputException("UNEXPECTED_ELEMENT", "Эта операция не принимает element");
            }
            default -> throw new InputException("ARRAY_OPERATION", "Операция недоступна для ArrayList");
        }
        boolean indexed = Set.of(OperationType.ADD_AT, OperationType.GET_AT, OperationType.SET_AT,
                OperationType.REMOVE_AT).contains(op.type());
        if (!indexed && op.index() != null)
            throw new InputException("UNEXPECTED_INDEX", "Эта операция не принимает index");
        if (indexed && (op.index() == null || op.index() < 0 ||
                op.index() > (op.type() == OperationType.ADD_AT ? size : size - 1)))
            throw new InputException("INDEX_RANGE", "Индекс вне диапазона: " + op.index() + "; size = " + size, "index",
                    op.index(), "size", size);
        if (op.type() == OperationType.ADD || op.type() == OperationType.ADD_AT) {
            if (size == MAX_SIZE)
                throw new InputException("SIZE_LIMIT", "Учебный лимит: " + MAX_SIZE + " элементов", "limit", MAX_SIZE);
            if (size == elementData.length) grownCapacity(size + 1);
        }
        if (op.type() == OperationType.ENSURE_CAPACITY) {
            if (op.minCapacity() == null)
                throw new InputException("MIN_CAPACITY_REQUIRED", "Укажите minCapacity (Java int)");
            if (op.minCapacity() > elementData.length && !(defaultEmpty && op.minCapacity() <= DEFAULT_CAPACITY))
                grownCapacity(op.minCapacity());
        }
        var before = capture ? snapshot() : null;
        current = op;
        recording = capture ? new ArrayList<>() : null;
        Result result = Result.array("VOID", null, null, null);
        try {
            emit("OPERATION_STARTED", "operation", "Начало " + op.type());
            if (indexed) emit("INDEX_CHECKED", "index", "Индекс допустим", "index", op.index(), "size", size);
            int index = op.index() == null ? size : op.index();
            switch (op.type()) {
                case ADD, ADD_AT -> {
                    emit("CAPACITY_CHECKED", "capacity", "Проверка места для новой ссылки", "minimumCapacity", size + 1,
                            "capacity", elementData.length);
                    if (size == elementData.length) reallocate(grownCapacity(size + 1), "CAPACITY_GROWN", size + 1);
                    if (op.type() == OperationType.ADD_AT && index < size) {
                        System.arraycopy(elementData, index, elementData, index + 1, size - index);
                        System.arraycopy(ids, index, ids, index + 1, size - index);
                        emit("ELEMENTS_SHIFTED_RIGHT", "shift",
                                "Эффект одного System.arraycopy: диапазон сдвинут вправо", "fromIndex", index,
                                "toIndex", index + 1, "length", size - index, "primitive", "System.arraycopy");
                    }
                    elementData[index] = input;
                    ids[index] = nextId++;
                    emit("ELEMENT_WRITTEN", "mutation", "Новая ссылка записана", "index", index);
                    size++;
                    if (op.type() == OperationType.ADD) result = Result.array("BOOLEAN", null, true, null);
                }
                case GET_AT, SET_AT, REMOVE_AT -> {
                    var old = Element.of(elementData[index]);
                    emit("ELEMENT_READ", "index", "Прямой доступ по индексу", "index", index, "element", old);
                    result = Result.array("ELEMENT", old, null, null);
                    if (op.type() == OperationType.SET_AT) {
                        elementData[index] = input;
                        ids[index] = nextId++;
                        emit("ELEMENT_REPLACED", "mutation", "Заменена ссылка; size и capacity прежние", "index",
                                index);
                    } else if (op.type() == OperationType.REMOVE_AT) {
                        if (index < size - 1) {
                            System.arraycopy(elementData, index + 1, elementData, index, size - index - 1);
                            System.arraycopy(ids, index + 1, ids, index, size - index - 1);
                            emit("ELEMENTS_SHIFTED_LEFT", "shift",
                                    "Эффект одного System.arraycopy: хвост сдвинут влево", "fromIndex", index + 1,
                                    "toIndex", index, "length", size - index - 1, "primitive", "System.arraycopy");
                        }
                        elementData[--size] = null;
                        ids[size] = 0;
                        emit("TAIL_CLEARED", "mutation", "Последняя ссылка очищена, size уменьшен", "index", size);
                    }
                }
                case INDEX_OF -> {
                    int found = -1;
                    for (int i = 0; i < size; i++) {
                        boolean equal = Objects.equals(input, elementData[i]);
                        emit("ELEMENT_COMPARED", "search", "Сравнение слева направо: null или equals", "index", i,
                                "equal", equal);
                        if (equal) {
                            found = i;
                            break;
                        }
                    }
                    emit(found < 0 ? "ELEMENT_NOT_FOUND" : "ELEMENT_FOUND", "search",
                            found < 0 ? "Значение не найдено: −1" : "Найдено первое вхождение", "index", found);
                    result = Result.array("INT", null, null, found);
                }
                case CLEAR -> {
                    Arrays.fill(elementData, 0, size, null);
                    Arrays.fill(ids, 0, size, 0);
                    size = 0;
                    emit("LIST_CLEARED", "mutation", "Все ссылки очищены; capacity сохранена");
                }
                case RESET -> {
                    fresh(resetCapacity);
                    emit("LIST_RESET", "operation", "Учебный reset: новая структура с выбранным конструктором",
                            "constructor", resetCapacity == null ? "default" : resetCapacity);
                    result = Result.array("RESET", null, null, null);
                }
                case ENSURE_CAPACITY -> {
                    int minimum = op.minCapacity();
                    emit("CAPACITY_CHECKED", "capacity",
                            "Default-empty и minCapacity ≤ " + DEFAULT_CAPACITY +
                                    ": выделение не требуется; отрицательный minCapacity — no-op",
                            "minimumCapacity", minimum);
                    if (minimum > elementData.length && !(defaultEmpty && minimum <= DEFAULT_CAPACITY))
                        reallocate(grownCapacity(minimum), "CAPACITY_RESERVED", minimum);
                }
                case TRIM_TO_SIZE -> {
                    if (size < elementData.length) reallocate(size, "CAPACITY_TRIMMED", size);
                    else
                        emit("CAPACITY_CHECKED", "capacity", "Ёмкость уже равна size; буфер и пустой маркер сохранены");
                }
                default -> throw new AssertionError(op.type());
            }
            emit("OPERATION_COMPLETED", "operation", "Операция завершена; состояние зафиксировано", "result", result);
            if (!capture) return null;
            return new Trace<>(ArrayListSnapshot.SCHEMA_VERSION, "ARRAY_LIST", op, result, before,
                    List.copyOf(recording), snapshot());
        } finally {
            recording = null;
            current = null;
        }
    }

    private void reallocate(int capacity, String event, int minimum) {
        int old = elementData.length;
        pending = new Object[capacity];
        pendingIds = new long[capacity];
        pendingId = capacity == 0 ? 0 : nextBufferId++;
        emit("ARRAY_ALLOCATED", "capacity", "Подготовлен другой буфер elementData", "oldCapacity", old, "newCapacity",
                capacity, "minimumCapacity", minimum, "minGrowth", minimum - old, "preferredGrowth", old >> 1);
        emit("ARRAY_COPY_STARTED", "capacity", "Копируются ссылки, объекты не клонируются", "length",
                Math.min(old, capacity), "primitive", "Arrays.copyOf / System.arraycopy");
        System.arraycopy(elementData, 0, pending, 0, Math.min(old, capacity));
        System.arraycopy(ids, 0, pendingIds, 0, Math.min(old, capacity));
        emit("ARRAY_COPY_COMPLETED", "capacity", "Ссылки перенесены в новый буфер", "length", Math.min(old, capacity));
        elementData = pending;
        ids = pendingIds;
        bufferId = pendingId;
        defaultEmpty = false;
        pending = null;
        pendingIds = null;
        emit(event, "capacity", "elementData переключён на новый буфер", "oldCapacity", old, "newCapacity", capacity,
                "minimumCapacity", minimum, "minGrowth", minimum - old, "preferredGrowth", old >> 1);
    }

    private void emit(String event, String stage, String message, Object... pairs) {
        if (recording == null) return;
        var details = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) details.put((String) pairs[i], pairs[i + 1]);
        recording.add(new Step<>(recording.size(), current, event, stage, message, Collections.unmodifiableMap(details),
                snapshot(event.equals("OPERATION_COMPLETED") ? "COMMITTED" : "WORKING")));
    }

    @Override
    public ArrayListSnapshot snapshot() {
        return snapshot("COMMITTED");
    }

    private ArrayListSnapshot snapshot(String phase) {
        return new ArrayListSnapshot("ARRAY_LIST", phase, size, elementData.length,
                defaultEmpty ? "DEFAULT_EMPTY" : elementData.length == 0 ? "EXPLICIT_EMPTY" : "ALLOCATED",
                initialCapacity,
                buffer(bufferId, elementData, ids), pending == null ? null : buffer(pendingId, pending, pendingIds));
    }

    private static Buffer buffer(long id, Object[] values, long[] ids) {
        var cells = new ArrayList<Cell>(values.length);
        for (int i = 0; i < values.length; i++) cells.add(ids[i] == 0 ? null : new Cell(ids[i], Element.of(values[i])));
        return new Buffer(id, values.length, Collections.unmodifiableList(cells));
    }
}
