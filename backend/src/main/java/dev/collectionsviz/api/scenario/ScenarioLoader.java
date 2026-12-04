package dev.collectionsviz.api.scenario;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLParser;
import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.command.Element;
import dev.collectionsviz.core.protocol.command.ElementType;
import dev.collectionsviz.core.protocol.command.KeySpec;
import dev.collectionsviz.core.protocol.command.KeyType;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;
import dev.collectionsviz.core.registry.CollectionRegistry;
import dev.collectionsviz.core.scenario.ScenarioDefinition;
import dev.collectionsviz.core.scenario.ScenarioExecutor;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Set;

final class ScenarioLoader {
    private static final int MAX_FILES = 64;
    private static final int MAX_BYTES = 32 * 1024;
    private static final int MAX_OPERATIONS = 64;

    private static final YAMLMapper YAML = YAMLMapper.builder(YAMLFactory.builder()
                    .streamReadConstraints(StreamReadConstraints.builder().maxNestingDepth(12)
                            .maxStringLength(512).maxNumberLength(16).build()).build())
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private ScenarioLoader() {
    }

    static List<ScenarioCatalog.Entry> discover(boolean local) {
        try {
            var resolver = new PathMatchingResourcePatternResolver();
            var resources = new ArrayList<>(Arrays.asList(resolver.getResources("classpath*:scenarios/**/*.y*ml")));
            if (resources.isEmpty()) throw invalid("No bundled scenarios found");
            if (local) resources.addAll(Arrays.asList(resolver.getResources("classpath*:local-scenarios/**/*.y*ml")));
            if (resources.size() > MAX_FILES) throw invalid("Catalog exceeds " + MAX_FILES + " scenario files");
            return resources.stream().map(ScenarioLoader::load).toList();
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot discover bundled scenarios", exception);
        }
    }

    private static ScenarioCatalog.Entry load(Resource resource) {
        try (var stream = resource.getInputStream()) {
            var bytes = stream.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw invalid("File exceeds " + MAX_BYTES + " bytes");
            var entry = parse(bytes, resource.getDescription());
            var definition = entry.definition();
            var group = definition.collection() == CollectionType.HASH_MAP ? "hashmap" : "arraylist";
            var path = resource.getURL().getPath();
            var stem = "/" + group + "/" + definition.id();
            if (!(path.endsWith(stem + ".yaml") || path.endsWith(stem + ".yml")))
                throw invalid("Expected path ending in " + stem + ".yaml");
            return entry;
        } catch (RuntimeException | IOException exception) {
            throw new IllegalArgumentException(resource.getDescription() + ": " + exception.getMessage(), exception);
        }
    }

    static ScenarioCatalog.Entry parse(byte[] bytes, String source) throws IOException {
        try (YAMLParser tokens = YAML.getFactory().createParser(bytes)) {
            while (tokens.nextToken() != null) {
                if (tokens.isCurrentAlias() || tokens.getTypeId() != null)
                    throw invalid("YAML aliases and explicit tags are unsupported at "
                            + tokens.currentTokenLocation());
            }
        }
        var root = YAML.readTree(bytes);
        fields(root, Set.of("collection", "id", "order", "ru", "en", "constructor", "operations"),
                Set.of("capture", "focus"));
        var collection = enumeration(CollectionType.class, root.get("collection"));
        var id = text(root.get("id"), 64);
        if (!id.matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")) throw invalid("Invalid scenario ID " + id);
        int order = integer(root.get("order"));
        if (order < 1 || order > 10000) throw invalid("order must be in 1..10000");
        var ru = metadata(root.get("ru"));
        var en = metadata(root.get("en"));

        var constructor = root.get("constructor");
        fields(constructor, Set.of("mode"), Set.of("capacity"));
        Integer capacity = switch (text(constructor.get("mode"), 16)) {
            case "DEFAULT" -> {
                if (constructor.has("capacity")) throw invalid("DEFAULT constructor forbids capacity");
                yield null;
            }
            case "EXPLICIT" -> {
                int value = integer(constructor.get("capacity"));
                if (collection == CollectionType.HASH_MAP && value == 0)
                    throw invalid("HashMap uses DEFAULT or an explicit capacity of 16, 32 or 64");
                yield value;
            }
            default -> throw invalid("Constructor mode must be DEFAULT or EXPLICIT");
        };
        var registry = CollectionRegistry.STANDARD.require(collection);
        registry.create(capacity);
        var captureSetup = !root.has("capture") || switch (text(root.get("capture"), 8)) {
            case "ALL" -> true;
            case "LAST" -> false;
            default -> throw invalid("capture must be ALL or LAST");
        };
        var focus = root.has("focus") ? focus(root.get("focus")) : null;
        var commands = root.get("operations");
        if (!commands.isArray() || commands.isEmpty() || commands.size() > MAX_OPERATIONS)
            throw invalid("operations must contain 1.." + MAX_OPERATIONS + " commands");
        var operations = new ArrayList<Operation>();
        // Equal scenario string literals shared a reference in the original Java definitions.
        var stringKeys = new HashMap<String, String>();
        for (var command : commands) {
            try {
                operations.add(operation(collection, command, stringKeys));
            } catch (IllegalArgumentException exception) {
                throw invalid("Operation " + (operations.size() + 1) + ": " + exception.getMessage());
            }
        }
        var scenario = new ScenarioDefinition(collection, id, capacity, operations, captureSetup);
        var variants = collection == CollectionType.HASH_MAP ? Arrays.asList(null, 16, 32, 64)
                : Arrays.asList(null, 0, 5, 256);
        for (var variant : variants) {
            var trace = ScenarioExecutor.execute(scenario, registry.create(variant));
            if (focus != null && trace.steps().stream().noneMatch(step -> step.event().equals(focus.event())
                    && focus.context().equals(step.details().get("context"))))
                throw invalid("focus did not match a captured step: " + focus);
        }
        return new ScenarioCatalog.Entry(scenario, order, new ScenarioCatalog.Metadata(id, ru, en, focus), source);
    }

    private static ScenarioCatalog.Text metadata(JsonNode node) {
        fields(node, Set.of("title", "description"), Set.of());
        return new ScenarioCatalog.Text(text(node.get("title"), 100), text(node.get("description"), 300));
    }

    private static ScenarioCatalog.Focus focus(JsonNode node) {
        fields(node, Set.of("event", "context"), Set.of());
        return new ScenarioCatalog.Focus(text(node.get("event"), 64), text(node.get("context"), 64));
    }

    private static Operation operation(CollectionType collection, JsonNode node, Map<String, String> stringKeys) {
        var type = enumeration(OperationType.class, node.get("type"));
        var arguments = switch (type) {
            case PUT -> Set.of("key", "value");
            case GET, REMOVE -> Set.of("key");
            case ADD, INDEX_OF -> Set.of("element");
            case GET_AT, REMOVE_AT -> Set.of("index");
            case ADD_AT, SET_AT -> Set.of("index", "element");
            case ENSURE_CAPACITY -> Set.of("minCapacity");
            case CLEAR, RESET, TRIM_TO_SIZE -> Set.<String>of();
            case SCENARIO -> throw invalid("Nested scenarios are unsupported");
        };
        boolean supported = switch (type) {
            case RESET, CLEAR -> true;
            case PUT, GET, REMOVE -> collection == CollectionType.HASH_MAP;
            default -> collection == CollectionType.ARRAY_LIST;
        };
        if (!supported) throw invalid(type + " is unsupported for " + collection);
        var required = new HashSet<>(arguments);
        required.add("type");
        fields(node, required, Set.of());
        return new Operation(type, node.has("key") ? key(node.get("key"), stringKeys) : null,
                node.hasNonNull("value") ? string(node.get("value"), 128) : null,
                node.has("index") ? integer(node.get("index")) : null,
                node.has("element") ? element(node.get("element")) : null,
                node.has("minCapacity") ? integer(node.get("minCapacity")) : null);
    }

    private static KeySpec key(JsonNode node, Map<String, String> stringKeys) {
        var type = enumeration(KeyType.class, node.get("type"));
        return switch (type) {
            case NULL -> {
                fields(node, Set.of("type"), Set.of());
                yield new KeySpec(type, null, null);
            }
            case STRING, INTEGER -> {
                fields(node, Set.of("type", "value"), Set.of());
                if (type == KeyType.INTEGER)
                    yield new KeySpec(type, Integer.toString(integer(node.get("value"))), null);
                var value = string(node.get("value"), 64);
                yield KeySpec.string(stringKeys.computeIfAbsent(value, literal -> literal));
            }
            case COLLISION -> {
                fields(node, Set.of("type", "value", "hashCodeOverride"), Set.of());
                yield KeySpec.collision(text(node.get("value"), 64), integer(node.get("hashCodeOverride")));
            }
        };
    }

    private static Element element(JsonNode node) {
        var type = enumeration(ElementType.class, node.get("type"));
        fields(node, type == ElementType.NULL ? Set.of("type") : Set.of("type", "value"), Set.of());
        return switch (type) {
            case NULL -> Element.of(null);
            case STRING -> Element.of(string(node.get("value"), 128));
            case INTEGER -> Element.of(integer(node.get("value")));
        };
    }

    private static void fields(JsonNode node, Set<String> required, Set<String> optional) {
        if (node == null || !node.isObject()) throw invalid("Expected an object with fields " + required);
        for (var field : required)
            if (!node.has(field)) throw invalid("Missing field " + field);
        node.fieldNames().forEachRemaining(field -> {
            if (!required.contains(field) && !optional.contains(field)) throw invalid("Unknown field " + field);
        });
    }

    private static <E extends Enum<E>> E enumeration(Class<E> type, JsonNode node) {
        var value = text(node, 64);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            throw invalid("Unsupported " + type.getSimpleName() + ": " + value);
        }
    }

    private static String text(JsonNode node, int limit) {
        var result = string(node, limit);
        if (result.isBlank()) throw invalid("Expected non-blank text");
        return result;
    }

    private static String string(JsonNode node, int limit) {
        if (node == null || !node.isTextual() || node.textValue().length() > limit)
            throw invalid("Expected a string of up to " + limit + " characters");
        return node.textValue();
    }

    private static int integer(JsonNode node) {
        if (node == null || !node.isIntegralNumber() || !node.canConvertToInt())
            throw invalid("Expected a Java int");
        return node.intValue();
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException(message);
    }
}
