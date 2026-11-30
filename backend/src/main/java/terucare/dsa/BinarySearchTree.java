package terucare.dsa;

import java.util.ArrayList;
import java.util.List;

/**
 * Stores expenses in a binary search tree using a "date|id" key.
 * ISO dates sort in date order, and the ID distinguishes same-day expenses.
 * Searching, inserting, and deleting take O(h), where h is the tree height.
 * The tree is not self-balancing, so h can grow to the number of entries.
 */
public class BinarySearchTree<T> {

  private static final class Node<T> {

    String key;
    T payload;
    Node<T> left;
    Node<T> right;

    Node(String key, T payload) {
      this.key = key;
      this.payload = payload;
    }
  }

  private Node<T> root;
  private int size;

  public int size() {
    return size;
  }

  /**
   * Compare the key, walk left or right, and insert at the first empty spot.
   * Return false if the key already exists.
   */
  public boolean insert(String key, T payload) {
    Node<T> node = new Node<>(key, payload);
    if (root == null) {
      root = node;
      size++;
      return true;
    }

    Node<T> current = root;
    while (true) {
      // * Smaller keys go left; larger keys go right.
      int comparison = key.compareTo(current.key);
      if (comparison == 0) return false;
      if (comparison < 0) {
        if (current.left == null) {
          current.left = node;
          size++;
          return true;
        }
        current = current.left;
      } else {
        if (current.right == null) {
          current.right = node;
          size++;
          return true;
        }
        current = current.right;
      }
    }
  }

  public boolean contains(String key) {
    return find(key) != null;
  }

  /** Find the payload stored under a key, or null. */
  public T find(String key) {
    Node<T> current = root;
    while (current != null) {
      int comparison = key.compareTo(current.key);
      if (comparison == 0) return current.payload;
      if (comparison < 0) {
        current = current.left;
      } else {
        current = current.right;
      }
    }
    return null;
  }

  /**
   * Delete the entry under a key using the classic three-case algorithm:
   *   1. leaf            -> unlink it
   *   2. one child       -> replace the node with its child
   *   3. two children    -> copy the in-order successor's key/payload into the
   *                         node, then delete the successor from the right subtree.
   * Returns the removed payload, or null when the key was not present.
   */
  public T delete(String key) {
    T removed = find(key);
    if (removed == null) return null;
    root = delete(root, key);
    size--;
    return removed;
  }

  private Node<T> delete(Node<T> node, String key) {
    if (node == null) return null;
    int cmp = key.compareTo(node.key);
    if (cmp < 0) {
      node.left = delete(node.left, key);
    } else if (cmp > 0) {
      node.right = delete(node.right, key);
    } else {
      if (node.left == null) return node.right; // cases 1 and 2
      if (node.right == null) return node.left; // case 2
      // * Two children: copy the smallest node from the right subtree.
      Node<T> successor = min(node.right);
      node.key = successor.key;
      node.payload = successor.payload;
      node.right = delete(node.right, successor.key);
    }
    return node;
  }

  private Node<T> min(Node<T> node) {
    while (node.left != null) node = node.left;
    return node;
  }

  /** All payloads in ascending key order (== chronological order for date keys). */
  public List<T> inOrder() {
    List<T> out = new ArrayList<>(size);
    inOrder(root, out);
    return out;
  }

  private void inOrder(Node<T> node, List<T> out) {
    if (node == null) return;
    // * Left, node, right visits keys in ascending order.
    inOrder(node.left, out);
    out.add(node.payload);
    inOrder(node.right, out);
  }

  /** All payloads in descending key order (newest first for date keys). */
  public List<T> reverseInOrder() {
    List<T> out = new ArrayList<>(size);
    reverseInOrder(root, out);
    return out;
  }

  private void reverseInOrder(Node<T> node, List<T> out) {
    if (node == null) return;
    // * Right, node, left reverses the order for the newest-first list.
    reverseInOrder(node.right, out);
    out.add(node.payload);
    reverseInOrder(node.left, out);
  }

  /**
   * Pruned range search: collect payloads with  fromKey <= key <= toKey  (inclusive).
   * Subtrees that cannot contain a match are skipped, so the search visits only
   * O(h + m) nodes instead of walking the whole tree.
   */
  public List<T> rangeSearch(String fromKey, String toKey) {
    List<T> out = new ArrayList<>();
    rangeSearch(root, fromKey, toKey, out);
    return out;
  }

  private void rangeSearch(
    Node<T> node,
    String fromKey,
    String toKey,
    List<T> out
  ) {
    if (node == null) return;
    boolean atOrAfterStart = fromKey.compareTo(node.key) <= 0;
    boolean atOrBeforeEnd = toKey.compareTo(node.key) >= 0;

    // * Visit a branch only when it can contain a matching key.
    if (atOrAfterStart) rangeSearch(node.left, fromKey, toKey, out);
    if (atOrAfterStart && atOrBeforeEnd) out.add(node.payload);
    if (atOrBeforeEnd) rangeSearch(node.right, fromKey, toKey, out);
  }

  /** Remove every entry. */
  public void clear() {
    root = null;
    size = 0;
  }
}
