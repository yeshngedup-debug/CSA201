package terucare.service;

import terucare.dsa.Stack;
import terucare.model.Expense;

/**
 * Keeps add and delete operations in a stack. The service pops the latest
 * record and reverses it when the user chooses Undo.
 */
public class UndoManager {

    public enum OpType { ADD, DELETE }

    /** One entry of the undo stack: what happened, and to which expense. */
    public record UndoRecord(OpType type, Expense expense) {
    }

    private final Stack<UndoRecord> history = new Stack<>();

    public void recordAdd(Expense expense) {
        history.push(new UndoRecord(OpType.ADD, expense));
    }

    public void recordDelete(Expense expense) {
        history.push(new UndoRecord(OpType.DELETE, expense));
    }

    /** Pop the most recent operation, or null when there is nothing to undo. */
    public UndoRecord undo() {
        return history.pop();
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }

    public void clear() {
        history.clear();
    }
}
