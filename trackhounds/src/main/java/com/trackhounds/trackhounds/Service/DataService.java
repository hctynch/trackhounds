package com.trackhounds.trackhounds.Service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.InvalidPathException;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import org.flywaydb.core.api.FlywayException;

import com.trackhounds.trackhounds.Config.DatabaseMigration;
import com.trackhounds.trackhounds.Config.LegacySchemaMigration;
import com.trackhounds.trackhounds.Config.TrackhoundsProperties;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;

/**
 * Backups, restores and the library of past hunts.
 *
 * TrackHounds keeps one hunt per database file, so a backup, an exported hunt
 * and an archived hunt are all the same thing: a consistent copy of the
 * database written with {@code VACUUM INTO} while the application runs.
 * Restoring copies a file <em>into</em> the live database through SQLite's
 * online backup API, so the application never has to close its connection or
 * restart. Every restore first writes a safety copy of the hunt that is open
 * to {@code backups/}.
 * <p>
 * Moving a hunt to another computer is the same file once more: <em>export</em>
 * writes it onto a flash drive, <em>import</em> on the other computer finds it
 * there and makes it the current hunt. A file written by a newer TrackHounds
 * than this one is refused: it would open, but be shown by the older rules.
 *
 * Works on plain JDBC only: it must not share the single pooled connection
 * with an open Hibernate transaction.
 */
@Service
public class DataService {

  private static final Logger LOG = LoggerFactory.getLogger(DataService.class);
  private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
  private static final byte[] SQLITE_HEADER = "SQLite format 3\0".getBytes(StandardCharsets.US_ASCII);
  static final String BACKUPS = "backups";
  static final String HUNTS = "hunts";
  static final String TEMP = "tmp";
  /** The folder on a flash drive that exported hunts are written to. */
  static final String EXPORT_FOLDER = "TrackHounds";
  /** A hunt is a few megabytes at most; anything far bigger on a drive is not looked into. */
  private static final long LARGEST_HUNT_FILE = 512L * 1024 * 1024;
  /** How many files of one folder of a drive are looked at. */
  private static final int FILES_PER_FOLDER = 40;

  private final DataSource dataSource;
  private final TrackhoundsProperties properties;
  private final FlashDrives flashDrives;
  private final Path databaseFile;
  /** What the files on the drives hold, by path, size and time, so a drive is read once and not on every look. */
  private volatile Map<String, Map<String, Object>> seenOnDrives = Map.of();

  public DataService(DataSource dataSource, TrackhoundsProperties properties, Environment environment, FlashDrives flashDrives) {
    this.dataSource = dataSource;
    this.properties = properties;
    this.flashDrives = flashDrives;
    String url = environment.getProperty("spring.datasource.url", "");
    this.databaseFile = url.startsWith("jdbc:sqlite:") ? Path.of(url.substring("jdbc:sqlite:".length())).toAbsolutePath() : null;
  }

  // ---------------------------------------------------------------- status

  /** Where the data lives and what copies exist. */
  public Map<String, Object> status() throws IOException {
    Map<String, Object> status = new LinkedHashMap<>();
    status.put("databaseFile", databaseFile == null ? null : databaseFile.toString());
    status.put("databaseSize", databaseFile != null && Files.isRegularFile(databaseFile) ? Files.size(databaseFile) : 0L);
    status.put("backupsDir", backupsDir().toString());
    status.put("huntsDir", huntsDir().toString());
    List<Map<String, Object>> backups = listBackups();
    status.put("backupCount", backups.size());
    status.put("lastBackup", backups.isEmpty() ? null : backups.get(0).get("savedAt"));
    status.put("hunt", currentHunt());
    return status;
  }

  // --------------------------------------------------------------- backups

  /** Write a backup to {@code backups/} and describe it. */
  public Map<String, Object> backup() throws IOException, SQLException {
    return backup(null);
  }

  /**
   * Write a backup that says in its name what it was taken before, such as
   * {@code trackhounds-before-stake-change-20261201-101500.db}.
   *
   * @param label a few words for the file name, or null for a plain backup
   */
  public Map<String, Object> backup(String label) throws IOException, SQLException {
    String words = label == null || label.isBlank() ? "" : slug(label) + "-";
    Path target = unique(backupsDir().resolve("trackhounds-" + words + stamp() + ".db"));
    snapshot(target);
    LOG.info("Backup written to {}", target);
    return describe(target, BACKUPS);
  }

  /** Backups newest first. */
  public List<Map<String, Object>> listBackups() throws IOException {
    return listDatabases(backupsDir(), BACKUPS);
  }

  /** Restore one of the files in {@code backups/}. */
  public Map<String, Object> restoreBackup(String fileName) throws IOException, SQLException {
    return restore(fileIn(backupsDir(), fileName, "backup"), fileName);
  }

  /** Remove a backup file. */
  public void deleteBackup(String fileName) throws IOException {
    Files.delete(fileIn(backupsDir(), fileName, "backup"));
    LOG.info("Backup {} deleted", fileName);
  }

  /**
   * A fresh consistent copy of the database in the temp folder, for downloading.
   * The caller deletes it when done.
   */
  public Path snapshotForDownload() throws IOException, SQLException {
    Path target = tempDir().resolve("download-" + stamp() + "-" + System.nanoTime() + ".db");
    snapshot(target);
    return target;
  }

  /**
   * The file name a downloaded copy gets: the same as on a flash drive, the
   * hunt's title and the time ("Piedmont Spring Trial 2026-12-03 14-05.db").
   */
  public String downloadName() {
    return exportName();
  }

  // --------------------------------------------------------------- restore

  /**
   * Replace the live database with the contents of an uploaded file.
   *
   * @param upload the uploaded bytes
   * @param name   the uploaded file's name, for messages
   */
  public Map<String, Object> restoreUpload(InputStream upload, String name) throws IOException, SQLException {
    Path temp = tempDir().resolve("upload-" + stamp() + "-" + System.nanoTime() + ".db");
    try {
      Files.copy(upload, temp, StandardCopyOption.REPLACE_EXISTING);
      return restore(temp, name == null || name.isBlank() ? "the uploaded file" : name);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  /**
   * Replace the live database with a copy of {@code source}. The file is
   * checked and, if it comes from a release candidate, upgraded on a temporary
   * copy first; the current database is backed up before it is overwritten.
   */
  public Map<String, Object> restore(Path source, String label) throws IOException, SQLException {
    return replaceCurrent(source, label, false);
  }

  /**
   * Replace the live database with a copy of {@code source}. The file is
   * checked first, so a file that is refused leaves nothing behind.
   *
   * @param archiveCurrent whether the hunt that is open is saved to past hunts
   *                       before it is replaced (opening a hunt), besides the
   *                       safety copy in {@code backups/} that is always taken
   */
  private Map<String, Object> replaceCurrent(Path source, String label, boolean archiveCurrent) throws IOException, SQLException {
    Path prepared = tempDir().resolve("restore-" + stamp() + "-" + System.nanoTime() + ".db");
    try {
      Map<String, Object> hunt = prepare(source, prepared, label);
      // With no hunt open (a new installation) there is nothing to keep: no empty file is written.
      boolean somethingOpen = currentHunt() != null;
      Map<String, Object> archived = archiveCurrent && somethingOpen ? archiveCurrentHunt() : null;
      Path safety = somethingOpen ? unique(backupsDir().resolve("trackhounds-before-restore-" + stamp() + ".db")) : null;
      if (safety != null) {
        snapshot(safety);
      }
      try (Connection connection = dataSource.getConnection()) {
        org.sqlite.SQLiteConnection sqlite = connection.unwrap(org.sqlite.SQLiteConnection.class);
        int rc = sqlite.getDatabase().restore("main", prepared.toString(), null);
        if (rc != 0) {
          throw new SQLException("SQLite restore failed with code " + rc);
        }
      }
      LOG.info("Database restored from {} (previous copy in {})", label, safety == null ? "none: no hunt was open" : safety);
      Map<String, Object> result = new LinkedHashMap<>();
      result.put("restoredFrom", label);
      result.put("safetyBackup", safety == null ? null : safety.toString());
      result.put("hunt", hunt);
      if (archiveCurrent) {
        result.put("archivedCurrent", archived);
      }
      return result;
    } finally {
      Files.deleteIfExists(prepared);
    }
  }

  // ------------------------------------------------------------ hunt files

  /** Archived hunts, newest first. */
  public List<Map<String, Object>> listHunts() throws IOException {
    return listDatabases(huntsDir(), HUNTS);
  }

  /** Save the current hunt to the library. */
  public Map<String, Object> archiveCurrentHunt() throws IOException, SQLException {
    Map<String, Object> hunt = currentHunt();
    if (hunt == null) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "There is no hunt to save.",
          Map.of("hunt", "Create a hunt before saving it to past hunts."));
    }
    Path target = unique(huntsDir().resolve(slug((String) hunt.get("title")) + "-" + stamp() + ".db"));
    snapshot(target);
    LOG.info("Hunt archived to {}", target);
    return describe(target, HUNTS);
  }

  /** Add an uploaded hunt file to the library without opening it. */
  public Map<String, Object> importHunt(InputStream upload, String name) throws IOException, SQLException {
    Path temp = tempDir().resolve("import-" + stamp() + "-" + System.nanoTime() + ".db");
    Path prepared = tempDir().resolve("import-ready-" + stamp() + "-" + System.nanoTime() + ".db");
    try {
      Files.copy(upload, temp, StandardCopyOption.REPLACE_EXISTING);
      Map<String, Object> hunt = prepare(temp, prepared, name == null || name.isBlank() ? "the uploaded file" : name);
      Path target = unique(huntsDir().resolve(slug((String) hunt.get("title")) + "-" + stamp() + ".db"));
      Files.createDirectories(target.getParent());
      Files.move(prepared, target, StandardCopyOption.REPLACE_EXISTING);
      LOG.info("Hunt imported to {}", target);
      return describe(target, HUNTS);
    } finally {
      Files.deleteIfExists(temp);
      Files.deleteIfExists(prepared);
    }
  }

  /**
   * Make an archived hunt the current one. The current hunt, if any, is saved
   * to the library first so nothing is lost.
   */
  public Map<String, Object> openHunt(String fileName) throws IOException, SQLException {
    return replaceCurrent(huntFile(fileName), fileName, true);
  }

  /** Remove an archived hunt file. */
  public void deleteHunt(String fileName) throws IOException {
    Files.delete(huntFile(fileName));
    LOG.info("Archived hunt {} deleted", fileName);
  }

  // -------------------------------------------------------------- transfer

  /**
   * What the export and import dialogs show: the flash drives that are plugged
   * in, the hunt files found on them (newest first), the hunt that is open,
   * and the name an exported file gets.
   */
  public Map<String, Object> transfer() {
    List<FlashDrives.Drive> drives = flashDrives.list();
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("drives", drives.stream().map(DataService::describeDrive).toList());
    result.put("files", huntFilesOn(drives));
    result.put("current", currentHunt());
    result.put("exportName", exportName());
    return result;
  }

  /**
   * Save the current hunt onto a flash drive, in its {@code TrackHounds}
   * folder, under a name that says which hunt it is and when it was saved.
   *
   * @param driveId the drive as {@link #transfer()} listed it
   * @return the file written: name, path, size, the hunt in it, and the drive
   */
  public Map<String, Object> exportTo(String driveId) throws IOException, SQLException {
    if (currentHunt() == null) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "There is no hunt to export.",
          Map.of("hunt", "Create a hunt or import one first."));
    }
    FlashDrives.Drive drive = flashDrives.list().stream().filter(candidate -> candidate.id().equals(driveId)).findFirst()
        .orElseThrow(() -> new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "That drive is no longer there.",
            Map.of("drive", "Plug the drive in again and choose it from the list.")));
    // Written on this computer first and copied over whole: the database is never held open on the drive.
    Path local = tempDir().resolve("export-" + stamp() + "-" + System.nanoTime() + ".db");
    try {
      snapshot(local);
      plainJournal(local);
      Path target;
      try {
        Path folder = drive.root().resolve(EXPORT_FOLDER);
        Files.createDirectories(folder);
        target = unique(folder.resolve(exportName()));
        Files.copy(local, target);
        try (FileChannel written = FileChannel.open(target, StandardOpenOption.WRITE)) {
          written.force(true);
        }
      } catch (IOException e) {
        LOG.warn("The hunt could not be exported to {}", drive.root(), e);
        throw new TrackHoundsAPIException(HttpStatus.INTERNAL_SERVER_ERROR,
            String.format("The hunt could not be saved to %s. Is the drive full or write-protected?", drive.name()),
            Map.of("drive", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
      }
      LOG.info("Hunt exported to {}", target);
      Map<String, Object> info = describe(target, "export");
      info.put("drive", drive.name());
      return info;
    } finally {
      Files.deleteIfExists(local);
    }
  }

  /**
   * What an uploaded file holds, without doing anything with it: the page
   * shows this before a hunt is opened.
   *
   * @return as for a file of the library: the hunt in it, whether it is
   *         readable, and whether it was written by a newer TrackHounds
   */
  public Map<String, Object> inspect(InputStream upload, String name) throws IOException {
    String label = name == null || name.isBlank() ? "the chosen file" : name;
    Path temp = tempDir().resolve("inspect-" + stamp() + "-" + System.nanoTime() + ".db");
    try {
      Files.copy(upload, temp, StandardCopyOption.REPLACE_EXISTING);
      Map<String, Object> info = describe(temp, "upload");
      if (!Boolean.TRUE.equals(info.get("readable"))) {
        throw notADatabase(label);
      }
      info.put("file", label);
      info.remove("path");
      info.remove("savedAt");
      return info;
    } finally {
      deleteWithJournals(temp);
    }
  }

  /**
   * Make an uploaded hunt file the current hunt. The hunt that is open, if
   * any, is saved to past hunts first.
   */
  public Map<String, Object> openUpload(InputStream upload, String name) throws IOException, SQLException {
    Path temp = tempDir().resolve("open-" + stamp() + "-" + System.nanoTime() + ".db");
    try {
      Files.copy(upload, temp, StandardCopyOption.REPLACE_EXISTING);
      return replaceCurrent(temp, name == null || name.isBlank() ? "the chosen file" : name, true);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  /**
   * Make a hunt file found on a flash drive the current hunt. The hunt that is
   * open, if any, is saved to past hunts first.
   *
   * @param path the file as {@link #transfer()} listed it
   */
  public Map<String, Object> openFromDrive(String path) throws IOException, SQLException {
    Path file = driveFile(path);
    return replaceCurrent(file, file.getFileName().toString(), true);
  }

  /** Add a hunt file found on a flash drive to past hunts without opening it. */
  public Map<String, Object> importFromDrive(String path) throws IOException, SQLException {
    Path file = driveFile(path);
    try (InputStream in = Files.newInputStream(file)) {
      return importHunt(in, file.getFileName().toString());
    }
  }

  /** The name an exported hunt file gets: the hunt's title and the time, readable in a file list. */
  String exportName() {
    Map<String, Object> hunt = currentHunt();
    String title = hunt == null || hunt.get("title") == null ? "" : (String) hunt.get("title");
    String clean = title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").replaceAll("\\s+", " ").trim().replaceAll("[. ]+$", "");
    if (clean.length() > 60) {
      clean = clean.substring(0, 60).trim();
    }
    if (clean.isEmpty()) {
      clean = "TrackHounds hunt";
    }
    return clean + " " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm")) + ".db";
  }

  private static Map<String, Object> describeDrive(FlashDrives.Drive drive) {
    Map<String, Object> info = new LinkedHashMap<>();
    info.put("id", drive.id());
    info.put("name", drive.name());
    info.put("free", drive.freeBytes());
    info.put("folder", drive.root().resolve(EXPORT_FOLDER).toString());
    return info;
  }

  /** The TrackHounds hunt files on the drives, newest first. Files that are something else are left out. */
  private List<Map<String, Object>> huntFilesOn(List<FlashDrives.Drive> drives) {
    Map<String, Map<String, Object>> seen = new HashMap<>();
    List<Map<String, Object>> files = new ArrayList<>();
    for (FlashDrives.Drive drive : drives) {
      for (Path file : candidates(drive.root())) {
        Map<String, Object> info = describeOnDrive(file, seen);
        if (info != null && Boolean.TRUE.equals(info.get("readable"))) {
          Map<String, Object> row = new LinkedHashMap<>(info);
          row.put("drive", drive.name());
          files.add(row);
        }
      }
    }
    seenOnDrives = seen;
    files.sort(Comparator.comparing((Map<String, Object> row) -> String.valueOf(row.get("savedAt"))).reversed());
    return files;
  }

  /** The .db files a hunt could be in: the drive's TrackHounds folder and its top folder. */
  private static List<Path> candidates(Path root) {
    List<Path> found = new ArrayList<>();
    for (Path folder : List.of(root.resolve(EXPORT_FOLDER), root)) {
      if (!Files.isDirectory(folder)) {
        continue;
      }
      try (Stream<Path> files = Files.list(folder)) {
        files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".db") && Files.isRegularFile(path))
            .limit(FILES_PER_FOLDER)
            .forEach(found::add);
      } catch (IOException | UncheckedIOException e) {
        LOG.debug("{} could not be listed", folder, e);
      }
    }
    return found;
  }

  /**
   * What a file on a drive holds. The file is copied to this computer and read
   * there, so nothing is opened, and no journal file is left, on the drive;
   * the answer is remembered until the file changes.
   */
  private Map<String, Object> describeOnDrive(Path file, Map<String, Map<String, Object>> seen) {
    try {
      long size = Files.size(file);
      if (size > LARGEST_HUNT_FILE) {
        return null;
      }
      String key = file.toAbsolutePath() + "|" + size + "|" + Files.getLastModifiedTime(file).toMillis();
      Map<String, Object> info = seenOnDrives.get(key);
      if (info == null) {
        Path copy = tempDir().resolve("look-" + stamp() + "-" + System.nanoTime() + ".db");
        try {
          Files.copy(file, copy, StandardCopyOption.REPLACE_EXISTING);
          info = describe(copy, "drive");
        } finally {
          deleteWithJournals(copy);
        }
        info.put("file", file.getFileName().toString());
        info.put("path", file.toString());
        info.put("size", size);
        info.put("savedAt", Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis()).toString());
      }
      seen.put(key, info);
      return info;
    } catch (IOException | RuntimeException e) {
      LOG.debug("{} could not be read", file, e);
      return null;
    }
  }

  /** A file on a drive by the path the page was given; only files that were listed are accepted. */
  private Path driveFile(String path) {
    try {
      Path wanted = Path.of(path == null ? "" : path).toAbsolutePath().normalize();
      for (FlashDrives.Drive drive : flashDrives.list()) {
        for (Path candidate : candidates(drive.root())) {
          if (candidate.toAbsolutePath().normalize().equals(wanted)) {
            return candidate;
          }
        }
      }
    } catch (InvalidPathException e) {
      LOG.debug("Not a path: {}", path);
    }
    throw new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "That file is no longer on the drive.",
        Map.of("file", "Plug the drive in again, or choose the file yourself."));
  }

  /** Switch a database file that nothing has open to the rollback journal: one file, readable from any medium. */
  private static void plainJournal(Path file) throws SQLException {
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file); Statement statement = connection.createStatement()) {
      statement.execute("pragma journal_mode=DELETE");
    }
  }

  /** Delete a temporary database with the journal files SQLite may have put beside it. */
  private static void deleteWithJournals(Path file) throws IOException {
    Files.deleteIfExists(file);
    Files.deleteIfExists(file.resolveSibling(file.getFileName() + "-wal"));
    Files.deleteIfExists(file.resolveSibling(file.getFileName() + "-shm"));
  }

  // --------------------------------------------------------------- helpers

  private Path dataDir() {
    Path dir = properties.getDataDir();
    if (dir == null && databaseFile != null) {
      dir = databaseFile.getParent();
    }
    if (dir == null) {
      dir = Path.of(".").toAbsolutePath();
    }
    return dir;
  }

  Path backupsDir() {
    return dataDir().resolve(BACKUPS);
  }

  Path huntsDir() {
    return dataDir().resolve(HUNTS);
  }

  private Path tempDir() throws IOException {
    Path dir = dataDir().resolve(TEMP);
    Files.createDirectories(dir);
    return dir;
  }

  private Path huntFile(String fileName) {
    return fileIn(huntsDir(), fileName, "hunt");
  }

  /** A file name inside one of the managed folders; never a path. */
  private static Path fileIn(Path dir, String fileName, String kind) {
    if (fileName == null || fileName.isBlank() || !fileName.toLowerCase(Locale.ROOT).endsWith(".db")
        || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Not a " + kind + " file name.", Map.of("file", "Not a " + kind + " file name."));
    }
    Path file = dir.resolve(fileName);
    if (!Files.isRegularFile(file)) {
      throw new TrackHoundsAPIException(HttpStatus.NOT_FOUND, "That " + kind + " file no longer exists.", Map.of("file", fileName));
    }
    return file;
  }

  /** The path, or a numbered variant of it, that does not exist yet (two copies in one second). */
  private static Path unique(Path path) {
    if (!Files.exists(path)) {
      return path;
    }
    String name = path.getFileName().toString();
    String base = name.substring(0, name.length() - 3);
    for (int i = 2;; i++) {
      Path candidate = path.resolveSibling(base + "-" + i + ".db");
      if (!Files.exists(candidate)) {
        return candidate;
      }
    }
  }

  private static String stamp() {
    return LocalDateTime.now().format(STAMP);
  }

  static String slug(String title) {
    if (title == null) {
      return "hunt";
    }
    String slug = title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    return slug.isEmpty() ? "hunt" : slug.length() > 60 ? slug.substring(0, 60) : slug;
  }

  /** A consistent copy of the live database, written while it is in use. */
  private void snapshot(Path target) throws IOException, SQLException {
    Files.createDirectories(target.getParent());
    Files.deleteIfExists(target);
    try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
      statement.execute("vacuum into '" + target.toString().replace("'", "''") + "'");
    }
  }

  /**
   * Check that {@code source} is a TrackHounds database, upgrade a copy of it
   * to the current layout, and return the hunt it holds.
   */
  private Map<String, Object> prepare(Path source, Path prepared, String label) throws IOException, SQLException {
    if (!Files.isRegularFile(source) || Files.size(source) < SQLITE_HEADER.length) {
      throw notADatabase(label);
    }
    try (InputStream in = Files.newInputStream(source)) {
      byte[] header = in.readNBytes(SQLITE_HEADER.length);
      if (!Arrays.equals(header, SQLITE_HEADER)) {
        throw notADatabase(label);
      }
    }
    Files.copy(source, prepared, StandardCopyOption.REPLACE_EXISTING);
    String url = "jdbc:sqlite:" + prepared;
    try {
      try (Connection connection = DriverManager.getConnection(url)) {
        if (!LegacySchemaMigration.tableExists(connection, "hunt_entity") || !LegacySchemaMigration.tableExists(connection, "dogs")) {
          throw notADatabase(label);
        }
        if (DatabaseMigration.isNewer(connection)) {
          throw newerVersion(label);
        }
      }
      // Legacy rewrite plus the versioned migrations, so a backup from any earlier version loads.
      DatabaseMigration.upgrade(url, null);
      try (Connection connection = DriverManager.getConnection(url)) {
        try (Statement statement = connection.createStatement()) {
          statement.execute("pragma wal_checkpoint(TRUNCATE)");
          statement.execute("pragma journal_mode=DELETE");
        }
        Map<String, Object> hunt = readHunt(connection);
        if (hunt == null) {
          throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, String.format("%s has no hunt in it.", label),
              Map.of("file", "The file is a TrackHounds database without a hunt."));
        }
        return hunt;
      }
    } catch (SQLException | FlywayException e) {
      LOG.warn("{} could not be prepared for restore: {}", label, e.getMessage());
      throw notADatabase(label);
    }
  }

  private static TrackHoundsAPIException notADatabase(String label) {
    return new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, String.format("%s is not a TrackHounds database.", label),
        Map.of("file", "Choose a backup or hunt file written by TrackHounds (a .db file)."));
  }

  private static TrackHoundsAPIException newerVersion(String label) {
    return new TrackHoundsAPIException(HttpStatus.BAD_REQUEST,
        String.format("%s was written by a newer version of TrackHounds. Update TrackHounds on this computer, then open the file again.", label),
        Map.of("file", "Docs and help has Check for updates."));
  }

  /** The hunt in the live database, or null. */
  private Map<String, Object> currentHunt() {
    try (Connection connection = dataSource.getConnection()) {
      return LegacySchemaMigration.tableExists(connection, "hunt_entity") ? readHunt(connection) : null;
    } catch (SQLException e) {
      LOG.warn("Could not read the current hunt", e);
      return null;
    }
  }

  private static Map<String, Object> readHunt(Connection connection) throws SQLException {
    try (Statement statement = connection.createStatement();
        ResultSet hunt = statement.executeQuery("select title, dates from hunt_entity order by id limit 1")) {
      if (!hunt.next()) {
        return null;
      }
      Map<String, Object> info = new LinkedHashMap<>();
      info.put("title", hunt.getString("title"));
      info.put("dates", hunt.getString("dates"));
      info.put("dogs", count(connection, "dogs"));
      info.put("judges", count(connection, "judge_entity"));
      info.put("scores", count(connection, "score"));
      return info;
    }
  }

  private static int count(Connection connection, String table) throws SQLException {
    if (!LegacySchemaMigration.tableExists(connection, table)) {
      return 0;
    }
    try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery("select count(*) from " + table)) {
      return rows.next() ? rows.getInt(1) : 0;
    }
  }

  private List<Map<String, Object>> listDatabases(Path dir, String kind) throws IOException {
    if (!Files.isDirectory(dir)) {
      return List.of();
    }
    List<Path> files;
    try (Stream<Path> stream = Files.list(dir)) {
      files = stream.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".db"))
          .sorted(Comparator.comparing((Path path) -> {
            try {
              return Files.getLastModifiedTime(path).toMillis();
            } catch (IOException e) {
              return 0L;
            }
          }).reversed())
          .toList();
    }
    List<Map<String, Object>> result = new ArrayList<>();
    for (Path file : files) {
      result.add(describe(file, kind));
    }
    return result;
  }

  /**
   * File facts plus the hunt inside it (read-only, tolerant of old layouts),
   * and whether the file comes from a newer TrackHounds than this one.
   */
  private Map<String, Object> describe(Path file, String kind) throws IOException {
    Map<String, Object> info = new LinkedHashMap<>();
    info.put("file", file.getFileName().toString());
    info.put("kind", kind);
    info.put("path", file.toString());
    info.put("size", Files.size(file));
    info.put("savedAt", Instant.ofEpochMilli(Files.getLastModifiedTime(file).toMillis()).toString());
    Map<String, Object> hunt = null;
    boolean newer = false;
    org.sqlite.SQLiteConfig config = new org.sqlite.SQLiteConfig();
    config.setReadOnly(true);
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file, config.toProperties())) {
      if (LegacySchemaMigration.tableExists(connection, "hunt_entity")) {
        hunt = readHunt(connection);
        newer = DatabaseMigration.isNewer(connection);
      }
    } catch (SQLException e) {
      LOG.debug("Could not read {}", file, e);
    }
    info.put("hunt", hunt);
    info.put("readable", hunt != null);
    // Written by a newer TrackHounds than this one: it cannot be opened here until this one is updated.
    info.put("newer", newer);
    return info;
  }
}
