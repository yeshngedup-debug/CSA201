package terucare.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import terucare.model.Expense;
import terucare.server.Json;

/**
 * Loads expenses from JSON at startup and saves them after each change.
 * A missing file starts with an empty expense list.
 */
public class FileStore {

  private final Path file;

  public FileStore(Path file) {
    this.file = file;
  }

  /** Load expenses from disk, or start empty if the file does not exist. */
  public List<Expense> load() {
    // * No saved file means a new installation starts with no expenses.
    if (!Files.exists(file)) return new ArrayList<>();
    try {
      String text = Files.readString(file, StandardCharsets.UTF_8);
      Object parsed = Json.parse(text);
      if (!(parsed instanceof List<?> list)) return new ArrayList<>();
      List<Expense> out = new ArrayList<>();
      for (Object item : list) {
        // * Convert each JSON object back into the Expense model used by Java.
        if (item instanceof Map<?, ?> m) {
          out.add(
            new Expense(
              String.valueOf(m.get("id")),
              String.valueOf(m.get("date")),
              ((Number) m.get("amount")).doubleValue(),
              String.valueOf(m.get("category")),
              String.valueOf(m.get("description")),
              m.containsKey("note") ? String.valueOf(m.get("note")) : ""
            )
          );
        }
      }
      return out;
    } catch (Exception e) {
      // ! Move unreadable data aside so it can be recovered manually.
      try {
        Files.move(
          file,
          file.resolveSibling(file.getFileName() + ".bad"),
          StandardCopyOption.REPLACE_EXISTING
        );
        System.err.println(
          "[FileStore] Unreadable " +
            file.getFileName() +
            " kept as " +
            file.getFileName() +
            ".bad (" +
            e.getMessage() +
            ")"
        );
      } catch (IOException moveError) {
        System.err.println(
          "[FileStore] Could not read " + file + " (" + e.getMessage() + ")"
        );
      }
      return new ArrayList<>();
    }
  }

  /** Write the full expense list to disk (atomic: temp file + move). */
  public void save(List<Expense> expenses) {
    // * Convert the complete current list into JSON-friendly maps.
    List<Object> rows = new ArrayList<>();
    for (Expense e : expenses) {
      Map<String, Object> row = new java.util.LinkedHashMap<>();
      row.put("id", e.getId());
      row.put("date", e.getDate());
      row.put("amount", e.getAmount());
      row.put("category", e.getCategory());
      row.put("description", e.getDescription());
      if (!e.getNote().isBlank()) {
        row.put("note", e.getNote());
      }
      rows.add(row);
    }
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
      // * Write a temporary file first, then replace the previous saved file.
      Files.writeString(tmp, Json.write(rows), StandardCharsets.UTF_8);
      try {
        Files.move(
          tmp,
          file,
          StandardCopyOption.REPLACE_EXISTING,
          StandardCopyOption.ATOMIC_MOVE
        );
      } catch (AtomicMoveNotSupportedException amnse) {
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
      }
    } catch (IOException e) {
      // ! The error is logged; the caller is not told that saving failed.
      System.err.println(
        "[FileStore] Could not save " + file + ": " + e.getMessage()
      );
    }
  }
}
