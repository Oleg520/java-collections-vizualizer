// JCV original code is GPL-2.0-only with the linking permission in
// licenses/JCV_LINKING_EXCEPTION.txt.

package dev.collectionsviz.core.scenario;

import dev.collectionsviz.core.engine.CollectionEngine;
import dev.collectionsviz.core.protocol.Step;
import dev.collectionsviz.core.protocol.Trace;
import dev.collectionsviz.core.protocol.command.Operation;
import dev.collectionsviz.core.protocol.command.OperationType;

import java.util.ArrayList;
import java.util.List;

public final class ScenarioExecutor {
    private static final int MAX_STEPS = 1024;

    private ScenarioExecutor() {
    }

    /** The caller serializes access to the engine. A failed execution may have mutated it. */
    public static <S> Trace<S> execute(ScenarioDefinition scenario, CollectionEngine<S> engine) {
        var before = engine.snapshot();
        var steps = new ArrayList<Step<S>>();
        var last = engine.resetForScenario(scenario.initialCapacity());
        append(steps, last);
        for (int i = 0; i < scenario.operations().size(); i++) {
            var operation = scenario.operations().get(i);
            try {
                last = operation.type() == OperationType.RESET
                        ? engine.resetForScenario(scenario.initialCapacity()) : engine.execute(operation);
                append(steps, last);
            } catch (RuntimeException exception) {
                throw new IllegalStateException("Operation " + (i + 1) + " (" + operation.type() + "): "
                        + exception.getMessage(), exception);
            }
        }
        return new Trace<>(last.schemaVersion(), last.collection(),
                new Operation(OperationType.SCENARIO, null, scenario.id()), last.result(),
                before, List.copyOf(steps), last.committed());
    }

    private static <S> void append(List<Step<S>> steps, Trace<S> trace) {
        if (steps.size() + trace.steps().size() > MAX_STEPS)
            throw new IllegalStateException("Scenario trace exceeds " + MAX_STEPS + " steps");
        for (var step : trace.steps())
            steps.add(new Step<>(steps.size(), step.operation(), step.event(), step.stage(), step.message(),
                    step.details(), step.snapshot()));
    }
}
