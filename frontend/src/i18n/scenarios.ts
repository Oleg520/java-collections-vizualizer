import type { Scenario } from "../api/types";
import type { Locale } from "./locale";

export function scenarioText(locale: Locale, scenario: Scenario) {
  return (
    scenario[locale] ?? {
      title: scenario.title,
      description: scenario.description,
    }
  );
}
