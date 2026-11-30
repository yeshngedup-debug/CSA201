package terucare.dsa;

/**
 * A linked-list stack for undo history. Last in, first out: push adds to the
 * top and pop removes from the top. Both operations take O(1).
 */
public class Stack<T> {

  private static final class Node<T> {

    final T value;
    final Node<T> next;

    Node(T value, Node<T> next) {
      this.value = value;
      this.next = next;
    }
  }

  private Node<T> top;
  private int size;

  /** Push an element onto the top of the stack. O(1). */
  public void push(T value) {
    // * Link the new node to the current top.
    top = new Node<>(value, top);
    size++;
  }

  /** Remove and return the top element. Returns null when the stack is empty. O(1). */
  public T pop() {
    // ! An empty stack has no value to remove.
    if (top == null) return null;
    T value = top.value;
    // * Move the top to the next node, then return the removed value.
    top = top.next;
    size--;
    return value;
  }

  /** Look at the top element without removing it. Returns null when empty. O(1). */
  public T peek() {
    return top == null ? null : top.value;
  }

  public boolean isEmpty() {
    return top == null;
  }

  public int size() {
    return size;
  }

  /** Remove everything. */
  public void clear() {
    top = null;
    size = 0;
  }
}
