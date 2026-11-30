package terucare.dsa;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Sorts category totals for the backend ranking endpoint. It splits the list,
 * sorts each half, then merges them. Equal values keep their original order.
 * Time: O(n log n); extra space: O(n).
 */
public final class MergeSort {

  private MergeSort() {
    // static utility class — no instances
  }

  /** Returns a NEW sorted list; the input list is not modified. */
  public static <T> List<T> sort(List<T> input, Comparator<T> comparator) {
    return mergeSort(new ArrayList<>(input), comparator);
  }

  private static <T> List<T> mergeSort(
    List<T> items,
    Comparator<T> comparator
  ) {
    // * A list with zero or one item is already sorted.
    if (items.size() <= 1) return items;

    // * Divide the list into two halves and sort each half.
    int mid = items.size() / 2;
    List<T> left = mergeSort(items.subList(0, mid), comparator);
    List<T> right = mergeSort(items.subList(mid, items.size()), comparator);

    // * Merge the sorted halves into one list.
    return merge(left, right, comparator);
  }

  /** Merge two already-sorted lists into one sorted list. */
  private static <T> List<T> merge(
    List<T> left,
    List<T> right,
    Comparator<T> comparator
  ) {
    List<T> result = new ArrayList<>(left.size() + right.size());
    int i = 0;
    int j = 0;

    // * Compare the first remaining item in each half.
    while (i < left.size() && j < right.size()) {
      // * Taking the left item on a tie preserves the original order of equals.
      if (comparator.compare(left.get(i), right.get(j)) <= 0) {
        result.add(left.get(i)); // left element wins ties (stability)
        i++;
      } else {
        result.add(right.get(j));
        j++;
      }
    }
    // * Copy any items left after one half becomes empty.
    while (i < left.size()) {
      result.add(left.get(i));
      i++;
    }
    while (j < right.size()) {
      result.add(right.get(j));
      j++;
    }

    return result;
  }
}
