import { useCallback, useEffect, useState } from "react";
import * as api from "../api";
import { formatAmount } from "../lib";
import { fromApi } from "../types";
import type { Expense, Toast } from "../types";

type Notify = (message: string, type: Toast["type"]) => void;

// * Load expenses and keep the screen in sync after API operations.
export function useExpenses(notify: Notify) {
  const [expenses, setExpenses] = useState<Expense[]>([]);
  const [canUndo, setCanUndo] = useState(false);
  const [apiOffline, setApiOffline] = useState(false);

  const showError = useCallback(
    (error: Error) => {
      setApiOffline(true);
      notify(error.message, "error");
    },
    [notify],
  );

  useEffect(() => {
    // * Load the saved expenses when the app opens.
    api
      .fetchExpenses()
      .then(({ expenses, canUndo }) => {
        setExpenses(expenses.map(fromApi));
        setCanUndo(canUndo);
        setApiOffline(false);
      })
      .catch(showError);
  }, [showError]);

  const addExpense = useCallback(
    (expense: Expense) => {
      api
        .addExpense(expense)
        .then((saved) => {
          // * Show the backend's saved expense, including its final ID and amount.
          setExpenses((current) => [fromApi(saved), ...current]);
          setCanUndo(true);
          setApiOffline(false);
          notify(
            `${saved.description} — ${formatAmount(saved.amount)} added`,
            "success",
          );
        })
        .catch(showError);
    },
    [notify, showError],
  );

  const deleteExpense = useCallback(
    (id: string) => {
      api
        .deleteExpense(id)
        .then(() => {
          setExpenses((current) =>
            current.filter((expense) => expense.id !== id),
          );
          setCanUndo(true);
          setApiOffline(false);
          notify("Transaction removed", "info");
        })
        .catch(showError);
    },
    [notify, showError],
  );

  const undoLast = useCallback(() => {
    api
      .undoLast()
      .then((result) => {
        const expense = fromApi(result.expense);
        if (result.action === "restored")
          setExpenses((current) => [expense, ...current]);
        if (result.action === "removed")
          setExpenses((current) =>
            current.filter((item) => item.id !== expense.id),
          );
        setCanUndo(result.canUndo);
        setApiOffline(false);
        notify(
          result.action === "skipped"
            ? "Nothing to undo"
            : `${expense.description} ${result.action}`,
          "info",
        );
      })
      .catch(showError);
  }, [notify, showError]);

  const clearAll = useCallback(() => {
    api
      .clearAllExpenses()
      .then(() => {
        setExpenses([]);
        setCanUndo(false);
        setApiOffline(false);
        notify("All data cleared", "info");
      })
      .catch(showError);
  }, [notify, showError]);

  return {
    expenses,
    canUndo,
    apiOffline,
    addExpense,
    deleteExpense,
    undoLast,
    clearAll,
  };
}
