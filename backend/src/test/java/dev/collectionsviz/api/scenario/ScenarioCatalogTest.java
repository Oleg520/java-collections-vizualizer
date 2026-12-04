package dev.collectionsviz.api.scenario;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.KeyType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
    void discoveryPreservesOrderAndLocalizesFromTheSameCatalog() throws Exception {
        var catalog = new ScenarioCatalog(ScenarioLoader.discover(false));
        for (var type : CollectionType.values()) {
            var originalIds = ScenarioFixtures.baselineIds(type);
            assertEquals(originalIds, catalog.list(type).stream().map(ScenarioCatalog.Metadata::id)
                    .filter(originalIds::contains).toList());
            for (var item : catalog.list(type)) {
                assertEquals(item.id(), catalog.require(type, item.id()).id());
                assertEquals(item.ru().title(), item.getTitle());
                assertEquals(item.ru().description(), item.getDescription());
                assertFalse(item.en().title().isBlank());
                assertFalse(item.en().description().isBlank());
            }
        }
        assertThrows(UnsupportedOperationException.class, () -> catalog.list(CollectionType.HASH_MAP).clear());
        assertEquals("UNKNOWN_SCENARIO", assertThrows(InputException.class,
                () -> catalog.require(CollectionType.ARRAY_LIST, "treeify")).reason());
    }

    @Test
    void startupDiscoversNewFilesAndRejectsBadDefinitions(@TempDir Path resources) throws Exception {
        var path = Files.createDirectories(resources.resolve("scenarios/arraylist")).resolve("test.yaml");
        var orders = ScenarioLoader.discover(false).stream()
                .filter(entry -> entry.definition().collection() == CollectionType.ARRAY_LIST)
                .map(ScenarioCatalog.Entry::order).toList();
        int freeOrder = java.util.stream.IntStream.rangeClosed(1, 10000)
                .filter(order -> !orders.contains(order)).findFirst().orElseThrow();
        var scenario = VALID.replace("order: 1", "order: " + freeOrder);
        Files.writeString(path, scenario);
        try (var loader = new URLClassLoader(new URL[]{resources.toUri().toURL()}, getClass().getClassLoader())) {
            var runner = new ApplicationContextRunner().withClassLoader(loader).withUserConfiguration(ScenarioCatalog.class);
            runner.run(context -> {
                assertNull(context.getStartupFailure());
                var catalog = context.getBean(ScenarioCatalog.class);
                var item = catalog.list(CollectionType.ARRAY_LIST).stream().filter(row -> row.id().equals("test"))
                        .findFirst().orElseThrow();
                assertEquals("Example", item.en().title());
                assertEquals(3, catalog.require(CollectionType.ARRAY_LIST, "test").operations().size());
            });

            Files.writeString(path, scenario + "unknown: true\n");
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

    @ParameterizedTest
    @ValueSource(strings = {
            "collection=BOGUS", "order=0", "order=1.5", "id=../../test", "capacity=257", "en= null",
            "value: -2147483648=value: -2147483649", "value: -2147483648=value: \"12\"",
            "value: \"null\"=value: null", "type: \"NULL\"=type: \"NULL\", value: null",
            "type: ADD=type: PUT", "type: ADD=type: SCENARIO", "type: ADD=type: ADD, index: 0",
            "type: ADD=type: ADD_AT, index: 2", "type: ADD=type: ADD, type: ADD",
            "mode: EXPLICIT=mode: DEFAULT", "capacity: 0=capacity: null",
            "Example=*alias", "Example=!custom Example",
            "Example=\"\"", "order: 1=order: 1\nextra: true"
    })
    void invalidDefinitionsFailStartupValidation(String substitution) {
        var pair = substitution.split("=", 2);
        var original = pair[0];
        String yaml;
        if (original.equals("en")) yaml = VALID.replaceFirst("(?m)^en: .*", "en:" + pair[1]);
        else if (List.of("collection", "order", "id", "capacity").contains(original))
            yaml = VALID.replaceFirst(original + ": [^,}\\n]+", original + ": " + pair[1]);
        else yaml = VALID.replaceFirst(java.util.regex.Pattern.quote(original),
                    java.util.regex.Matcher.quoteReplacement(pair[1]));
        assertNotEquals(VALID, yaml);
        assertThrows(Exception.class, () -> parse(yaml), yaml);
    }

    @Test
    void trailingDocumentsAreRejected() {
        assertThrows(Exception.class, () -> parse(VALID + "---\n" + VALID));
    }

    private static ScenarioCatalog.Entry parse(String yaml) throws Exception {
        return parse(yaml, "example.yaml");
    }

    private static ScenarioCatalog.Entry parse(String yaml, String source) throws Exception {
        return ScenarioLoader.parse(yaml.getBytes(StandardCharsets.UTF_8), source);
    }
}
