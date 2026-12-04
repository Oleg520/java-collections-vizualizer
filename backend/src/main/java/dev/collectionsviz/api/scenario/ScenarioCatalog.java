package dev.collectionsviz.api.scenario;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.collectionsviz.core.protocol.CollectionType;
import dev.collectionsviz.core.protocol.InputException;
import dev.collectionsviz.core.scenario.ScenarioDefinition;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public final class ScenarioCatalog {
    public record Text(String title, String description) {
    }

    public record Focus(String event, String context) {
    }

    public record Metadata(String id, Text ru, Text en, @JsonInclude(JsonInclude.Include.NON_NULL) Focus focus) {
        public String getTitle() {
            return ru.title();
        }

        public String getDescription() {
            return ru.description();
        }
    }

    record Entry(ScenarioDefinition definition, int order, Metadata metadata, String source) {
    }

    private final Map<String, Entry> byId;
    private final List<Entry> ordered;

    @Autowired
    public ScenarioCatalog(Environment environment) {
        this(ScenarioLoader.discover(environment.matchesProfiles("local-scenarios")));
    }

    ScenarioCatalog(List<Entry> entries) {
        var ids = new HashMap<String, Entry>();
        var sorted = new ArrayList<>(entries);
        sorted.sort(Comparator.comparing((Entry e) -> e.definition().collection()).thenComparingInt(Entry::order));
        Entry previous = null;
        for (var entry : sorted) {
            var duplicate = ids.putIfAbsent(entry.definition().id(), entry);
            if (duplicate != null)
                throw conflict("Duplicate scenario ID", duplicate, entry);
            if (previous != null && previous.definition().collection() == entry.definition().collection()
                    && previous.order() == entry.order())
                throw conflict("Duplicate display order " + entry.order(), previous, entry);
            previous = entry;
        }
        byId = Map.copyOf(ids);
        ordered = List.copyOf(sorted);
    }

    private static IllegalArgumentException conflict(String reason, Entry first, Entry second) {
        return new IllegalArgumentException(reason + ": " + first.source() + " and " + second.source());
    }

    public List<Metadata> list(CollectionType collection) {
        return ordered.stream().filter(entry -> entry.definition().collection() == collection)
                .map(Entry::metadata).toList();
    }

    public ScenarioDefinition require(CollectionType collection, String id) {
        var entry = byId.get(id);
        if (entry == null || entry.definition().collection() != collection)
            throw new InputException("UNKNOWN_SCENARIO", "Неизвестный сценарий");
        return entry.definition();
    }
}
