import type { Message } from "../../i18n/errors";
import { useI18n } from "../../i18n/LocaleProvider";
import { useState, type FormEvent, type ReactNode } from "react";
import type {
  ArrayCommand,
  LinkedCommand,
  Element,
  Operation,
  Session,
} from "../../api/types/index";

export function LinkedCommandPanel({
  metrics,
  busy,
  blocked = false,
  session,
  onCommand,
  onError,
}: {
  metrics: ReactNode;
  busy: boolean;
  blocked?: boolean;
  session: Session | null;
  onCommand: (op: Operation) => void;
  onError: (error: Message) => void;
}) {
  const { t } = useI18n();
  const commands: [ArrayCommand | LinkedCommand, string][] = [
    ["ADD", "add(E)"],
    ["ADD_AT", "add(index, E)"],
    ["GET_AT", "get(index)"],
    ["SET_AT", "set(index, E)"],
    ["REMOVE_AT", "remove(index)"],
    ["INDEX_OF", "indexOf(E)"],
    ["REMOVE_ELEMENT", "remove(Object)"],
    ["LAST_INDEX_OF", "lastIndexOf(E)"],
    ["ADD_FIRST", "addFirst(E)"],
    ["GET_FIRST", "getFirst()"],
    ["REMOVE_FIRST", "removeFirst()"],
    ["ADD_LAST", "addLast(E)"],
    ["GET_LAST", "getLast()"],
    ["REMOVE_LAST", "removeLast()"],
    ["CLEAR", "clear()"],
    ["RESET", t("arraylist.ArrayCommandPanel.reset_new_structure")],
  ];

  const [mode, setMode] = useState<ArrayCommand | LinkedCommand>("ADD");
  const [type, setType] = useState<Element["type"]>("STRING");
  const [value, setValue] = useState("A");
  const [index, setIndex] = useState("0");
  const indexed = ["ADD_AT", "GET_AT", "SET_AT", "REMOVE_AT"].includes(mode);
  const valued = [
    "ADD",
    "ADD_AT",
    "SET_AT",
    "INDEX_OF",
    "LAST_INDEX_OF",
    "REMOVE_ELEMENT",
    "ADD_FIRST",
    "ADD_LAST",
  ].includes(mode);
  const int = (s: string) =>
    /^-?\d+$/.test(s) && Number(s) >= -2147483648 && Number(s) <= 2147483647;
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (
      (indexed && !int(index)) ||
      (valued && type === "INTEGER" && !int(value))
    ) {
      onError({
        key: "arraylist.ArrayCommandPanel.enter_a_whole_number_within_the",
      });
      return;
    }
    onCommand({
      type: mode,
      key: null,
      value: null,
      ...(indexed ? { index: Number(index) } : {}),
      ...(valued
        ? { element: { type, value: type === "NULL" ? null : value } }
        : {}),
    });
  };
  return (
    <section
      className="workbench-controls command-panel panel"
      aria-label={t("linked.operations")}
    >
      <div className="controls-top has-constructor">{metrics}</div>
      <form className="command-form array-command-form" onSubmit={submit}>
        <label className="field">
          <span>{t("arraylist.ArrayCommandPanel.operation")}</span>
          <select
            aria-label={t("arraylist.ArrayCommandPanel.operation")}
            value={mode}
            onChange={(e) =>
              setMode(e.target.value as ArrayCommand | LinkedCommand)
            }
          >
            {commands.map(([id, name]) => (
              <option key={id} value={id}>
                {name}
              </option>
            ))}
          </select>
        </label>
        {indexed && (
          <label className="field">
            <span>{t("arraylist.ArrayCommandPanel.index")}</span>
            <input
              aria-label={t("arraylist.ArrayCommandPanel.index")}
              value={index}
              inputMode="numeric"
              onChange={(e) => setIndex(e.target.value)}
            />
          </label>
        )}
        {valued && (
          <>
            <label className="field">
              <span>{t("arraylist.ArrayCommandPanel.element_type")}</span>
              <select
                aria-label={t("arraylist.ArrayCommandPanel.element_type")}
                value={type}
                onChange={(e) => setType(e.target.value as Element["type"])}
              >
                <option value="STRING">String</option>
                <option value="INTEGER">Integer</option>
                <option value="NULL">null</option>
              </select>
            </label>
            {type !== "NULL" && (
              <label className="field">
                <span>{t("arraylist.ArrayCommandPanel.element")}</span>
                <input
                  aria-label={t("arraylist.ArrayCommandPanel.element")}
                  value={value}
                  maxLength={128}
                  onChange={(e) => setValue(e.target.value)}
                />
              </label>
            )}
          </>
        )}
        <button
          type="submit"
          className="primary-button"
          aria-label={t("arraylist.ArrayCommandPanel.execute", {
            "0": commands.find(([id]) => id === mode)?.[1],
          })}
          disabled={busy || blocked || !session}
        >
          {t("arraylist.ArrayCommandPanel.execute_button")}
        </button>
      </form>
      <div className="input-caption">
        {mode === "REMOVE_AT"
          ? t(
              "arraylist.ArrayCommandPanel.remove_int_index_returns_the_element",
            )
          : mode === "RESET"
            ? t(
                "arraylist.ArrayCommandPanel.teaching_reset_restores_the_current_session",
              )
            : t("linked.element_hint")}
      </div>
    </section>
  );
}
