import { useCallback, useEffect, useRef, useState } from "react";
import * as api from "../api";
import { formatAmount } from "../lib";
import { fromApi } from "../types";
import type { Expense, Toast } from "../types";

type Notify = (message: string, type: Toast["type"]) => void;

function errorMessage(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

// * The backend supplies the expense list and its summary together.
export function useExpenses(notify: Notify) {
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [summary, setSummary] = useState<api.ExpenseSummary | null>(null);
  const [canUndo, setCanUndo] = useState(false);
  const [apiOffline, setApiOffline] = useState(false);
  const requestNumber = useRef(0);

  const refresh = useCallback(async () => {
    const number = ++requestNumber.current;
    try {
      const result = await api.fetchExpenses();
      // ! Ignore a response if a newer refresh has already started.
      if (number !== requestNumber.current) return;
      setExpenses(result.expenses.map(fromApi));
      setSummary(result.summary);
      setCanUndo(result.canUndo);
      setApiOffline(false);
    } catch (error) {
      if (number !== requestNumber.current) return;
      setApiOffline(true);
      notify(errorMessage(error, "Could not load expenses"), "error");
    }
  }, [notify]);

  useEffect(() => {
    void refresh();
    return () => {
      requestNumber.current++;
    };
  }, [refresh]);

  const addExpense = useCallback(
    async (expense: Expense) => {
      try {
        const saved = await api.addExpense(expense);
        notify(
          `${saved.description} — ${formatAmount(saved.amount)} added`,
          "success",
        );
        await refresh();
      } catch (error) {
        notify(errorMessage(error, "Could not add expense"), "error");
      }
    },
    [notify, refresh],
  );

  const deleteExpense = useCallback(
    async (id: string) => {
      try {
        await api.deleteExpense(id);
        notify("Transaction removed", "info");
        await refresh();
      } catch (error) {
        notify(errorMessage(error, "Could not delete expense"), "error");
      }
    },
    [notify, refresh],
  );

  const undoLast = useCallback(async () => {
    try {
      const result = await api.undoLast();
      notify(
        result.action === "skipped"
          ? "Nothing to undo"
          : `${result.expense.description} ${result.action}`,
        "info",
      );
      await refresh();
    } catch (error) {
      notify(errorMessage(error, "Could not undo"), "error");
    }
  }, [notify, refresh]);

  const clearAll = useCallback(async () => {
    try {
      await api.clearAllExpenses();
      notify("All data cleared", "info");
      await refresh();
    } catch (error) {
      notify(errorMessage(error, "Could not clear expenses"), "error");
    }
  }, [notify, refresh]);

  return {
    expenses,
    summary,
    canUndo,
    apiOffline,
    addExpense,
    deleteExpense,
    undoLast,
    clearAll,
  };
}
