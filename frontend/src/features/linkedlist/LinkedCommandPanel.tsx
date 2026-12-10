import type { Message } from "../../i18n/errors";
import { useI18n } from "../../i18n/LocaleProvider";
import { useState, type FormEvent, type ReactNode } from "react";
import type {
  Element,
  LinkedCommand,
  Operation,
  Session,
} from "../../api/types";

const options: [LinkedCommand, string, string][] = [
  ["ADD", "add(e)", "add(e)"],
  ["ADD_AT", "add(i, e)", "add(index, e)"],
  ["GET_AT", "get(i)", "get(index)"],
  ["SET_AT", "set(i, e)", "set(index, e)"],
  ["REMOVE_AT", "remove(i)", "remove(index)"],
  ["REMOVE_VALUE", "remove(Object)", "remove(Object)"],
  ["INDEX_OF", "indexOf(e)", "indexOf(e)"],
  ["LAST_INDEX_OF", "lastIndexOf(e)", "lastIndexOf(e)"],
  ["ADD_FIRST", "addFirst(e)", "addFirst(e)"],
  ["GET_FIRST", "getFirst()", "getFirst()"],
  ["REMOVE_FIRST", "removeFirst()", "removeFirst()"],
  ["ADD_LAST", "addLast(e)", "addLast(e)"],
  ["GET_LAST", "getLast()", "getLast()"],
  ["REMOVE_LAST", "removeLast()", "removeLast()"],
  ["CLEAR", "clear()", "clear()"],
  ["RESET", "RESET", "RESET"],
];
export function LinkedCommandPanel({
  metrics,
  busy,
  blocked = false,
  session,
  onCommand,
  onError,
  onCreate,
}: {
  metrics: ReactNode;
  busy: boolean;
  blocked?: boolean;
  session: Session | null;
  onCommand: (op: Operation) => void;
  onError: (error: Message) => void;
  onCreate: (capacity?: number) => void;
}) {
  const { locale, t } = useI18n();
  const [mode, setMode] = useState<LinkedCommand>("ADD");
  const [type, setType] = useState<Element["type"]>("STRING");
  const [value, setValue] = useState("Java");
  const [index, setIndex] = useState("0");
  const input = [
    "ADD",
    "ADD_AT",
    "SET_AT",
    "REMOVE_VALUE",
    "INDEX_OF",
    "LAST_INDEX_OF",
    "ADD_FIRST",
    "ADD_LAST",
  ].includes(mode);
  const indexed = ["ADD_AT", "GET_AT", "SET_AT", "REMOVE_AT"].includes(mode);
  const numeric = (v: string) =>
    /^-?\d+$/.test(v) && Number(v) >= -2147483648 && Number(v) <= 2147483647;
  const submit = (event: FormEvent) => {
    event.preventDefault();
    if (
      (indexed && !numeric(index)) ||
      (input && type === "INTEGER" && !numeric(value))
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
      ...(input
        ? { element: { type, value: type === "NULL" ? null : value } }
        : {}),
    });
  };
  return (
    <section
      className="workbench-controls command-panel panel"
      aria-label={
        locale === "en" ? "LinkedList operations" : "Операции LinkedList"
      }
    >
      <div className="controls-top has-constructor">
        <div className="array-constructor">
          <button
            className="secondary-button"
            disabled={busy || blocked}
            onClick={() => onCreate()}
          >
            {locale === "en"
              ? "Create empty LinkedList"
              : "Создать пустой LinkedList"}
          </button>
          <p>
            {locale === "en"
              ? "Creating replaces the current collection."
              : "Создание заменит текущую коллекцию."}
          </p>
        </div>
        {metrics}
      </div>
      <form className="command-form array-command-form" onSubmit={submit}>
        <label className="field">
          <span>{locale === "en" ? "Operation" : "Операция"}</span>
          <select
            value={mode}
            onChange={(e) => setMode(e.target.value as LinkedCommand)}
          >
            {options.map(([id, ru, en]) => (
              <option key={id} value={id}>
                {locale === "en" ? en : ru}
              </option>
            ))}
          </select>
        </label>
        {indexed && (
          <label className="field">
            <span>{t("arraylist.ArrayCommandPanel.index")}</span>
            <input
              aria-label={t("arraylist.ArrayCommandPanel.index")}
              inputMode="numeric"
              value={index}
              onChange={(e) => setIndex(e.target.value)}
            />
          </label>
        )}
        {input && (
          <>
            <label className="field">
              <span>{locale === "en" ? "Element type" : "Тип элемента"}</span>
              <select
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
                  maxLength={128}
                  value={value}
                  onChange={(e) => setValue(e.target.value)}
                />
              </label>
            )}
          </>
        )}
        <button
          className="primary-button"
          disabled={busy || blocked || !session}
        >
          {locale === "en" ? "Execute" : "Выполнить"}
        </button>
      </form>
      <div className="input-caption">
        {locale === "en"
          ? "Up to 128 nodes · String, Integer, null"
          : "До 128 узлов · String, Integer, null"}
      </div>
    </section>
  );
}
