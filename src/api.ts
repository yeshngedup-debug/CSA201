// * Use the configured API URL, or Vite's /api proxy during development.
const API_BASE: string = import.meta.env.VITE_API_URL ?? "/api";

export interface ApiExpense {
  id: string;
  date: string;
  amount: number;
  category: string;
  description: string;
  note?: string;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let res: Response;
  try {
    res = await fetch(`${API_BASE}${path}`, {
      ...init,
      headers: init?.body ? { "Content-Type": "application/json" } : undefined,
    });
  } catch {
    throw new Error(
      "Cannot reach the Java backend — is it running? Start it with backend\\run.bat",
    );
  }
  // * Read the response and turn backend errors into a message for the user.
  const body: unknown = await res.json().catch(() => null);
  if (!res.ok) {
    const error =
      body && typeof body === "object" && "error" in body ? body.error : null;
    const message =
      typeof error === "string" ? error : `Request failed (${res.status})`;
    throw new Error(message);
  }
  return body as T;
}

export interface ExpenseListResponse {
  expenses: ApiExpense[];
  canUndo: boolean;
  summary: ExpenseSummary;
}

export interface ExpenseSummary {
  total: number;
  count: number;
  average: number;
  topCategory: string | null;
  topAmount: number;
  categoryTotals: Record<string, number>;
  canUndo: boolean;
}

export interface UndoResponse {
  action: "restored" | "removed" | "skipped";
  expense: ApiExpense;
  canUndo: boolean;
}

export function fetchExpenses(): Promise<ExpenseListResponse> {
  return request<ExpenseListResponse>("/expenses");
}

export async function fetchExpenseRange(
  from: string,
  to: string,
): Promise<ApiExpense[]> {
  const query = new URLSearchParams({ from, to });
  const result = await request<{ expenses: ApiExpense[] }>(
    `/expenses/range?${query}`,
  );
  return result.expenses;
}

export async function addExpense(
  expense: Omit<ApiExpense, "id"> & { id?: string },
): Promise<ApiExpense> {
  const result = await request<{ expense: ApiExpense }>("/expenses", {
    method: "POST",
    body: JSON.stringify(expense),
  });
  return result.expense;
}

export async function deleteExpense(id: string): Promise<void> {
  await request<{ expense: ApiExpense }>(
    `/expenses/${encodeURIComponent(id)}`,
    { method: "DELETE" },
  );
}

export function undoLast(): Promise<UndoResponse> {
  return request<UndoResponse>("/undo", { method: "POST" });
}

export async function clearAllExpenses(): Promise<void> {
  await request<{ cleared: boolean }>("/expenses", { method: "DELETE" });
}
