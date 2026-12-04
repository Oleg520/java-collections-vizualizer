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
        var before = scenario.captureSetup() ? engine.snapshot() : null;
        var steps = new ArrayList<Step<S>>();
        var reset = engine.resetForScenario(scenario.initialCapacity(), scenario.captureSetup());
        if (reset != null) append(steps, reset);
        Trace<S> last = null;
        for (int i = 0; i < scenario.operations().size(); i++) {
            var operation = scenario.operations().get(i);
            boolean capture = scenario.captureSetup() || i == scenario.operations().size() - 1;
            try {
                if (operation.type() == OperationType.RESET)
                    last = engine.resetForScenario(scenario.initialCapacity(), capture);
                else if (capture) last = engine.execute(operation);
                else engine.executeUnrecorded(operation);
                if (capture) append(steps, last);
            } catch (RuntimeException exception) {
                throw new IllegalStateException("Operation " + (i + 1) + " (" + operation.type() + "): "
                        + exception.getMessage(), exception);
            }
        }
        return new Trace<>(last.schemaVersion(), last.collection(),
                new Operation(OperationType.SCENARIO, null, scenario.id()), last.result(),
                scenario.captureSetup() ? before : last.before(), List.copyOf(steps), last.committed());
    }

    private static <S> void append(List<Step<S>> steps, Trace<S> trace) {
        if (steps.size() + trace.steps().size() > MAX_STEPS)
            throw new IllegalStateException("Scenario trace exceeds " + MAX_STEPS + " steps");
        for (var step : trace.steps())
            steps.add(new Step<>(steps.size(), step.operation(), step.event(), step.stage(), step.message(),
                    step.details(), step.snapshot()));
    }
}
