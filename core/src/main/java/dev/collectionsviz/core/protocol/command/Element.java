// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.protocol.command;

import dev.collectionsviz.core.protocol.InputException;

public record Element(ElementType type, String value) {
    private static final int MAX_VALUE_LENGTH = 128;

    public static Object parse(Element element) {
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

    public static Element of(Object value) {
        return new Element(
                value == null ? ElementType.NULL : value instanceof Integer ? ElementType.INTEGER : ElementType.STRING,
                value == null ? null : value.toString());
    }
}
