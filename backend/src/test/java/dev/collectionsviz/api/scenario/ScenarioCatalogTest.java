package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ScenarioCatalogTest {
    private static final String VALID = """
            collection: ARRAY_LIST
            id: test
            order: 1
            ru: {title: "Пример", description: "Описание"}
            en: {title: Example, description: Description}
            constructor: {mode: EXPLICIT, capacity: 0}
            operations:
              - {type: ADD, element: {type: "NULL"}}
              - {type: ADD, element: {type: STRING, value: "null"}}
              - {type: ADD, element: {type: INTEGER, value: -2147483648}}
            """;

    @Test
    void catalogOrdersEntriesAndRejectsCrossCollectionLookup() throws Exception {
        var first = parse(VALID);
        var second = parse(VALID.replace("id: test", "id: another").replace("order: 1", "order: 2"));
        var catalog = new ScenarioCatalog(List.of(second, first));
        var entries = catalog.list(CollectionType.ARRAY_LIST);
        assertEquals(List.of("test", "another"), entries.stream().map(ScenarioCatalog.Metadata::id).toList());
        assertEquals(first.definition(), catalog.require(CollectionType.ARRAY_LIST, "test"));
        assertEquals("Пример", entries.getFirst().getTitle());
        assertEquals("Описание", entries.getFirst().getDescription());
        assertEquals("Example", entries.getFirst().en().title());
        assertThrows(UnsupportedOperationException.class, entries::clear);
        assertEquals("UNKNOWN_SCENARIO", assertThrows(InputException.class,
                () -> catalog.require(CollectionType.HASH_MAP, "test")).reason());
    }

    @Test
    void startupDiscoversNewFilesAndRejectsBadDefinitions(@TempDir Path resources) throws Exception {
        var path = Files.createDirectories(resources.resolve("scenarios/arraylist")).resolve("test.yaml");
        Files.writeString(path, VALID);
        try (var loader = new URLClassLoader(new URL[]{resources.toUri().toURL()}, getClass().getClassLoader()) {
            @Override
            public Enumeration<URL> getResources(String name) throws IOException {
                return name.startsWith("scenarios/") ? findResources(name) : super.getResources(name);
            }
        }) {
            var runner = new ApplicationContextRunner().withClassLoader(loader).withUserConfiguration(ScenarioCatalog.class);
            runner.run(context -> {
                assertNull(context.getStartupFailure());
                var catalog = context.getBean(ScenarioCatalog.class);
                var item = catalog.list(CollectionType.ARRAY_LIST).stream().filter(row -> row.id().equals("test"))
                        .findFirst().orElseThrow();
                assertEquals("Example", item.en().title());
                assertEquals(3, catalog.require(CollectionType.ARRAY_LIST, "test").operations().size());
            });

            Files.writeString(path, VALID + "unknown: true\n");
            runner.run(context -> {
                var cause = context.getStartupFailure();
                assertNotNull(cause);
                while (cause.getCause() != null) cause = cause.getCause();
                assertTrue(cause.getMessage().contains("Unknown field unknown"));
            });
        }
    }

    @Test
    void rejectsScenariosExceedingTheOperationBudget() {
        var yaml = VALID + "  - {type: CLEAR}\n".repeat(62);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> parse(yaml))
                .getMessage().contains("operations must contain"));
    }

    @Test
    void capacityAndTypedValuesHaveExactSemantics() throws Exception {
        var definition = parse(VALID).definition();
        assertEquals(0, definition.initialCapacity());
        assertEquals(List.of(Element.of(null), Element.of("null"), Element.of(Integer.MIN_VALUE)),
                definition.operations().stream().map(operation -> operation.element()).toList());
        var mapYaml = VALID.split("operations:", 2)[0].replace("ARRAY_LIST", "HASH_MAP")
                .replace("mode: EXPLICIT, capacity: 0", "mode: DEFAULT")
                + "operations:\n  - {type: PUT, key: {type: \"NULL\"}, value: null}\n";
        var map = parse(mapYaml);
        assertEquals(KeyType.NULL, map.definition().operations().getFirst().key().type());
        assertNull(map.definition().operations().getFirst().value());
    }

    @Test
    void duplicateIdsAndOrdersIdentifyBothSources() throws Exception {
        var first = parse(VALID);
        var duplicate = parse(VALID.replace("order: 1", "order: 2"), "duplicate.yaml");
        var error = assertThrows(IllegalArgumentException.class, () -> new ScenarioCatalog(List.of(first, duplicate)));
        assertTrue(error.getMessage().contains("Duplicate scenario ID: example.yaml and duplicate.yaml"));
        var order = parse(VALID.replace("id: test", "id: another"), "order.yaml");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> new ScenarioCatalog(List.of(first, order)))
                .getMessage().contains("Duplicate display order 1"));
    }

    static Stream<Arguments> invalidDefinitions() {
        return Stream.of(
                invalid("unsupported collection", "collection: ARRAY_LIST", "collection: BOGUS", "Unsupported CollectionType"),
                invalid("unsupported operation", "type: ADD", "type: PUT", "Operation 1: PUT is unsupported for ARRAY_LIST"),
                invalid("nested scenario", "type: ADD", "type: SCENARIO", "Nested scenarios are unsupported"),
                invalid("wrong integer scalar", "value: -2147483648", "value: \"12\"", "Expected a Java int"),
                invalid("overflow", "value: -2147483648", "value: -2147483649", "Expected a Java int"),
                invalid("wrong string scalar", "value: \"null\"", "value: null", "Expected a string"),
                invalid("missing field", "  - {type: ADD, element: {type: \"NULL\"}}", "  - {type: ADD}",
                        "Operation 1: Missing field element"),
                invalid("unknown field", "order: 1", "order: 1\nextra: true", "Unknown field extra"),
                invalid("incompatible argument", "type: ADD", "type: ADD, index: 0", "Operation 1: Unknown field index"),
                invalid("null with payload", "type: \"NULL\"", "type: \"NULL\", value: null", "Unknown field value"),
                invalid("constructor mode", "mode: EXPLICIT", "mode: DEFAULT", "DEFAULT constructor forbids capacity"),
                invalid("missing localized text", "en: {title: Example, description: Description}", "en: {title: Example}",
                        "Missing field description"),
                invalid("defined alias", "en: {title: Example, description: Description}",
                        "en: {title: &name Example, description: *name}", "YAML aliases and explicit tags are unsupported"),
                invalid("explicit tag", "title: Example", "title: !custom Example", "YAML aliases and explicit tags are unsupported"),
                Arguments.of("duplicate field", VALID.replace("order: 1", "order: 1\norder: 2"),
                        JsonParseException.class, "Duplicate field 'order'"),
                Arguments.of("trailing document", VALID + "---\n" + VALID,
                        MismatchedInputException.class, "Trailing token"));
    }

    private static Arguments invalid(String name, String before, String after, String diagnostic) {
        return Arguments.of(name, VALID.replace(before, after), IllegalArgumentException.class, diagnostic);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidDefinitions")
    void rejectsInvalidDefinitions(String name, String yaml, Class<? extends Exception> type, String diagnostic) {
        var failure = assertThrows(type, () -> parse(yaml), name);
        assertTrue(failure.getMessage().contains(diagnostic), failure::getMessage);
    }

    @Test
    void preflightRejectsInvalidConstructorAndIndexWithEngineReasons() {
        var capacity = assertThrows(InputException.class, () -> parse(VALID.replace("capacity: 0", "capacity: 257")));
        assertEquals("ARRAY_INITIAL_CAPACITY", capacity.reason());
        var invalidIndex = VALID.replace("type: ADD, element: {type: \"NULL\"}",
                "type: ADD_AT, index: 2, element: {type: \"NULL\"}");
        var failure = assertThrows(IllegalStateException.class, () -> parse(invalidIndex));
        assertTrue(failure.getMessage().contains("Operation 1 (ADD_AT)"), failure::getMessage);
        assertEquals("INDEX_RANGE", assertInstanceOf(InputException.class, failure.getCause()).reason());
    }

    private static ScenarioCatalog.Entry parse(String yaml) throws Exception {
        return parse(yaml, "example.yaml");
    }

    private static ScenarioCatalog.Entry parse(String yaml, String source) throws Exception {
        return ScenarioLoader.parse(yaml.getBytes(StandardCharsets.UTF_8), source);
    }
}
