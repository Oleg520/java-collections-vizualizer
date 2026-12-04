package dev.collectionsviz.api.scenario;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

final class PublicScenarioSources {
    static final Path RESOURCES = Path.of("src/main/resources");

    private PublicScenarioSources() {
    }

    static List<Path> files() throws IOException {
        try (var paths = Files.walk(RESOURCES.resolve("scenarios"))) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().matches(".+\\.ya?ml"))
                    .sorted().toList();
        }
    }

    static List<ScenarioCatalog.Entry> entries() throws IOException {
        var entries = new java.util.ArrayList<ScenarioCatalog.Entry>();
        for (var path : files()) entries.add(ScenarioLoader.parse(Files.readAllBytes(path), path.toString()));
        entries.sort(Comparator.comparingInt(ScenarioCatalog.Entry::order));
        return List.copyOf(entries);
    }
}
