package terucare.service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import terucare.dsa.BinarySearchTree;
import terucare.dsa.HashTable;
import terucare.dsa.MergeSort;
import terucare.model.Expense;
import terucare.store.FileStore;

/**
 * Handles expense operations and keeps the data structures in sync.
 * The tree stores expenses by date, hash tables track IDs and category totals,
 * the stack tracks undo history, and merge sort ranks categories.
 * Synchronized methods keep concurrent API requests from changing the data
 * structures at the same time.
 */
public class ExpenseService {

  /** The 8 categories the frontend offers; anything else is rejected. */
  public static final List<String> CATEGORIES = List.of(
    "Food",
    "Transport",
    "Entertainment",
    "Shopping",
    "Health",
    "Education",
    "Utilities",
    "Other"
  );

  /** Thrown when validation fails; carries one message per offending field. */
  public static final class ValidationException extends Exception {

    public final Map<String, String> fields;

    public ValidationException(Map<String, String> fields) {
      super(String.join("; ", fields.values()));
      this.fields = fields;
    }
  }

  private final BinarySearchTree<Expense> byDate = new BinarySearchTree<>();
  private final HashTable<String, Expense> byId = new HashTable<>();
  private final HashTable<String, Double> categoryTotals = new HashTable<>();
  private final UndoManager undoManager = new UndoManager();
  private final FileStore store;

  public ExpenseService(FileStore store) {
    this.store = store;
    // * Rebuild the in-memory indexes from the saved file when the API starts.
    for (Expense e : store.load()) index(e);
  }

  // ─── Queries ─────────────────────────────────────────────────────────

  /** All expenses, newest first (reverse in-order traversal of the BST). */
  public synchronized List<Expense> listAll() {
    return byDate.reverseInOrder();
  }

  public record Snapshot(
    List<Expense> expenses,
    Map<String, Object> summary,
    boolean canUndo
  ) {}

  /** Read the expenses and summary together so they describe the same state. */
  public synchronized Snapshot snapshot() {
    // * The shared lock keeps list, totals, and undo status from different changes
    // * from being mixed together while another request is writing.
    return new Snapshot(listAll(), summary(), undoManager.canUndo());
  }

  /**
   * Find expenses between two dates, including both dates.
   */
  public synchronized List<Expense> searchByDateRange(String from, String to) {
    Map<String, String> errors = new LinkedHashMap<>();
    LocalDate fromDate = parseDate(from, "from", errors);
    LocalDate toDate = parseDate(to, "to", errors);
    if (!errors.isEmpty()) throw new IllegalArgumentException(
      String.join("; ", errors.values())
    );
    if (fromDate.isAfter(toDate)) {
      throw new IllegalArgumentException(
        "'from' date must be on or before 'to' date"
      );
    }
    // * Adding the highest character includes every ID on the last date.
    return byDate.rangeSearch(from, to + Character.MAX_VALUE);
  }

  /**
   * Rank category totals from highest to lowest using merge sort.
   */
  public synchronized List<Map.Entry<String, Double>> rankedCategories() {
    List<Map.Entry<String, Double>> entries = new ArrayList<>();
    for (String category : categoryTotals.keys()) {
      entries.add(Map.entry(category, round2(categoryTotals.get(category))));
    }
    // * Sort from the largest category total to the smallest.
    return MergeSort.sort(
      entries,
      Comparator.comparingDouble(Map.Entry<String, Double>::getValue).reversed()
    );
  }

  /** Build the response for the backend summary endpoint. */
  public synchronized Map<String, Object> summary() {
    // * Sum the tree's expenses, then use the category table and merge sort to rank.
    double total = 0;
    for (Expense e : byDate.inOrder()) total += e.getAmount();
    int count = byDate.size();
    List<Map.Entry<String, Double>> ranked = rankedCategories();

    Map<String, Object> out = new LinkedHashMap<>();
    out.put("total", round2(total));
    out.put("count", count);
    out.put("average", count == 0 ? 0 : round2(total / count));
    out.put("topCategory", ranked.isEmpty() ? null : ranked.get(0).getKey());
    out.put("topAmount", ranked.isEmpty() ? 0 : ranked.get(0).getValue());
    Map<String, Object> totals = new LinkedHashMap<>();
    for (Map.Entry<String, Double> entry : ranked)
      totals.put(entry.getKey(), entry.getValue());
    out.put("categoryTotals", totals);
    out.put("canUndo", undoManager.canUndo());
    return out;
  }

  public synchronized boolean canUndo() {
    return undoManager.canUndo();
  }

  // ─── Mutations ───────────────────────────────────────────────────────

  /**
   * Validate the expense, update the indexes, record undo history, and save.
   */
  public synchronized Expense add(
    Expense candidate
  ) throws ValidationException {
    // * Reject invalid fields before changing any index or writing to disk.
    Map<String, String> errors = validate(candidate);
    if (!errors.isEmpty()) throw new ValidationException(errors);

    String id = uniqueId(candidate.getId());
    Expense expense = new Expense(
      id,
      candidate.getDate(),
      round2(candidate.getAmount()),
      candidate.getCategory(),
      candidate.getDescription(),
      candidate.getNote()
    );

    // * Keep the tree, hash tables, undo history, and file in sync.
    index(expense);
    undoManager.recordAdd(expense);
    store.save(listAll());
    return expense;
  }

  /** Delete by id; the deletion is pushed onto the undo stack. */
  public synchronized Expense delete(String id) {
    // * The ID hash table locates the expense needed by all other indexes.
    Expense expense = byId.get(id);
    if (expense == null) return null;
    unindex(expense);
    undoManager.recordDelete(expense);
    store.save(listAll());
    return expense;
  }

  /**
   * Reverse the latest add or delete. Return null if there is no history.
   */
  public synchronized Map<String, Object> undo() {
    // * Pop the most recent operation: undoing add removes; undoing delete restores.
    UndoManager.UndoRecord record = undoManager.undo();
    if (record == null) return null;

    Expense expense = record.expense();
    String action;
    if (record.type() == UndoManager.OpType.ADD) {
      unindex(expense); // undoing an add removes it again
      action = "removed";
    } else if (
      byId.containsKey(expense.getId()) || byDate.contains(expense.bstKey())
    ) {
      // ! Do not restore an expense if its ID or tree key is already used.
      return Map.of(
        "action",
        "skipped",
        "expense",
        expense,
        "canUndo",
        undoManager.canUndo()
      );
    } else {
      index(expense); // undoing a delete restores it
      action = "restored";
    }
    store.save(listAll());

    return Map.of(
      "action",
      action,
      "expense",
      expense,
      "canUndo",
      undoManager.canUndo()
    );
  }

  /** Erase everything (dashboard "Clear all data" button). */
  public synchronized void clearAll() {
    // * Clear every index and the undo stack before saving the empty list.
    byDate.clear();
    byId.clear();
    categoryTotals.clear();
    undoManager.clear();
    store.save(listAll());
  }

  // ─── Internal helpers ────────────────────────────────────────────────

  /** Insert an expense into all three indexes. */
  private void index(Expense expense) {
    // * Add the expense to the date tree, ID table, and category totals.
    byDate.insert(expense.bstKey(), expense);
    byId.put(expense.getId(), expense);
    Double current = categoryTotals.get(expense.getCategory());
    categoryTotals.put(
      expense.getCategory(),
      (current == null ? 0 : current) + expense.getAmount()
    );
  }

  /** Remove an expense from all three indexes. */
  private void unindex(Expense expense) {
    // * Remove the expense from the same three indexes.
    byDate.delete(expense.bstKey());
    byId.remove(expense.getId());
    Double current = categoryTotals.get(expense.getCategory());
    if (current == null) return;
    double updated = current - expense.getAmount();
    if (updated <= 0.005) categoryTotals.remove(expense.getCategory());
    else categoryTotals.put(expense.getCategory(), updated);
  }

  /** Accept a client-supplied id, but guarantee uniqueness. */
  private String uniqueId(String requested) {
    // * Keep a supplied ID only when unused; otherwise generate and check another.
    if (
      requested != null && !requested.isBlank() && !byId.containsKey(requested)
    ) return requested;
    String id;
    do {
      id = "e" + System.currentTimeMillis() + (int) (Math.random() * 1000);
    } while (byId.containsKey(id));
    return id;
  }

  /** Collect validation messages before storing an expense. */
  private Map<String, String> validate(Expense e) {
    // * Collect all field errors so the API can report them in one response.
    Map<String, String> errors = new LinkedHashMap<>();

    if (e.getDate() == null || e.getDate().isBlank()) {
      errors.put("date", "Date is required");
    } else {
      try {
        LocalDate date = LocalDate.parse(e.getDate());
        if (date.isAfter(LocalDate.now())) errors.put(
          "date",
          "Date cannot be in the future"
        );
      } catch (DateTimeParseException ex) {
        errors.put("date", "Date must be in yyyy-MM-dd format");
      }
    }

    if (!Double.isFinite(e.getAmount()) || e.getAmount() <= 0) {
      errors.put("amount", "Amount must be greater than 0");
    } else if (e.getAmount() > 1_000_000) {
      errors.put("amount", "Amount is unrealistically large");
    }

    if (e.getCategory() == null || !CATEGORIES.contains(e.getCategory())) {
      errors.put(
        "category",
        "Category must be one of: " + String.join(", ", CATEGORIES)
      );
    }

    if (e.getDescription() == null || e.getDescription().isBlank()) {
      errors.put("description", "Description is required");
    } else if (e.getDescription().length() > 200) {
      errors.put("description", "Description must be 200 characters or fewer");
    }

    return errors;
  }

  private LocalDate parseDate(
    String value,
    String field,
    Map<String, String> errors
  ) {
    try {
      return LocalDate.parse(value);
    } catch (Exception ex) {
      errors.put(field, "'" + field + "' must be in yyyy-MM-dd format");
      return null;
    }
  }

  private static double round2(double v) {
    return Math.round(v * 100.0) / 100.0;
  }
}
