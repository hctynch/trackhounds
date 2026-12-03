package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;

import com.trackhounds.trackhounds.Config.DatabaseMigration;
import com.trackhounds.trackhounds.Config.LegacySchemaMigrationTest;
import com.trackhounds.trackhounds.Config.TrackhoundsProperties;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

/**
 * Backups, restores and the past-hunts library, exercised against the live
 * test database. Not transactional on purpose: the service needs the single
 * pooled connection for itself.
 */
@SpringBootTest
@ActiveProfiles("test")
class DataServiceTest {

  @Autowired
  private DataService dataService;
  @Autowired
  private DogService dogService;
  @Autowired
  private HuntService huntService;
  @Autowired
  private HuntRepository huntRepository;
  @Autowired
  private JudgeRepository judgeRepository;
  @Autowired
  private DaysRepository daysRepository;
  @Autowired
  private TrackhoundsProperties properties;

  /** The folder that stands in for a flash drive in the tests (application-test.properties). */
  private Path drive;

  @BeforeEach
  void setUp() throws IOException {
    drive = properties.getTransfer().getDrives().get(0);
    clearDatabase();
    deleteFiles(dataService.backupsDir());
    deleteFiles(dataService.huntsDir());
    unplugDrive();
  }

  @AfterEach
  void tearDown() throws IOException {
    clearDatabase();
    deleteFiles(dataService.backupsDir());
    deleteFiles(dataService.huntsDir());
    unplugDrive();
  }

  private void plugInDrive() throws IOException {
    Files.createDirectories(drive);
  }

  private void unplugDrive() throws IOException {
    deleteFiles(drive.resolve(DataService.EXPORT_FOLDER));
    Files.deleteIfExists(drive.resolve(DataService.EXPORT_FOLDER));
    deleteFiles(drive);
    Files.deleteIfExists(drive);
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> list(Map<String, Object> answer, String key) {
    return (List<Map<String, Object>>) answer.get(key);
  }

  @SuppressWarnings("unchecked")
  private static String titleIn(Map<String, Object> answer) {
    return (String) ((Map<String, Object>) answer.get("hunt")).get("title");
  }

  /** A copy of a hunt file marked as written by a TrackHounds one schema version ahead of this one. */
  private static Path fromANewerVersion(Path huntFile, Path target) throws Exception {
    Files.copy(huntFile, target);
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + target); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) "
          + "select max(installed_rank) + 1, '" + (DatabaseMigration.latestVersion() + 1) + "', 'from a later version', 'SQL', 'V_later.sql', 0, 'test', installed_on, 0, 1 from flyway_schema_history");
    }
    return target;
  }

  private void clearDatabase() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
  }

  private static void deleteFiles(Path dir) throws IOException {
    if (!Files.isDirectory(dir)) {
      return;
    }
    try (Stream<Path> files = Files.list(dir)) {
      for (Path file : files.toList()) {
        Files.deleteIfExists(file);
      }
    }
  }

  private void hunt(String title, String... dogs) {
    huntRepository.save(new HuntEntity(title, "2026", StakeType.ALL_AGE, 5));
    judgeRepository.save(new JudgeEntity(1, "", "Judge"));
    for (String dog : dogs) {
      dogService.createDogs(List.of(new DogEntity(dog, "Dog " + dog, StakeType.ALL_AGE, "O", "S", "D")));
    }
    if (dogs.length > 0) {
      dogService.createScore(new ScoreDto(1, "08:00:00", 1, "08:10:00", new String[] { dogs[0] }, new int[] { 35 }, 5));
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void backupIsAReadableCopyOfTheLiveDatabase() throws Exception {
    hunt("Spring trial", "1", "2");
    Map<String, Object> backup = dataService.backup();
    Path file = Path.of((String) backup.get("path"));
    assertTrue(Files.isRegularFile(file));
    assertTrue(((String) backup.get("file")).startsWith("trackhounds-"));
    Map<String, Object> hunt = (Map<String, Object>) backup.get("hunt");
    assertEquals("Spring trial", hunt.get("title"));
    assertEquals(2, hunt.get("dogs"));
    assertEquals(1, hunt.get("scores"));

    // The copy is a complete database on its own.
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file); Statement statement = connection.createStatement()) {
      assertTrue(statement.executeQuery("select count(*) from dogs where number = '2'").getInt(1) == 1);
    }

    List<Map<String, Object>> backups = dataService.listBackups();
    assertEquals(1, backups.size());
    Map<String, Object> status = dataService.status();
    assertEquals(1, status.get("backupCount"));
    assertNotNull(status.get("lastBackup"));
    assertEquals("Spring trial", ((Map<String, Object>) status.get("hunt")).get("title"));
  }

  @Test
  void aBackupCanSayInItsNameWhatItWasTakenBefore() throws Exception {
    hunt("Spring trial", "1");
    Map<String, Object> labelled = dataService.backup("Before stake change!");
    assertTrue(((String) labelled.get("file")).startsWith("trackhounds-before-stake-change-"), (String) labelled.get("file"));
    assertTrue(Files.isRegularFile(Path.of((String) labelled.get("path"))));
    // The label only names the file: it is a backup like any other and restores like one.
    assertEquals(1, dataService.listBackups().size());
    assertNotNull(dataService.restoreBackup((String) labelled.get("file")).get("hunt"));
    assertTrue(((String) dataService.backup("  ").get("file")).matches("trackhounds-\\d{8}-\\d{6}(-\\d+)?\\.db"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void restoreReplacesTheLiveDataAndKeepsASafetyCopy() throws Exception {
    hunt("First hunt", "1");
    Path saved = Path.of((String) dataService.backup().get("path"));

    clearDatabase();
    hunt("Second hunt", "7", "8");
    assertEquals("Second hunt", huntService.getHunt().getTitle());

    Map<String, Object> result = dataService.restore(saved, "first.db");
    assertEquals("First hunt", ((Map<String, Object>) result.get("hunt")).get("title"));
    assertEquals("First hunt", huntService.getHunt().getTitle());
    assertEquals(List.of("1"), dogService.getDogs().stream().map(DogEntity::getNumber).toList());
    assertEquals(38.5, dogService.getDogByNumber("1").getPoints(), "scores came back with the hunt");

    // The hunt that was replaced is still available.
    Path safety = Path.of((String) result.get("safetyBackup"));
    assertTrue(Files.isRegularFile(safety));
    assertTrue(safety.getFileName().toString().contains("before-restore"));
    Map<String, Object> restoredAgain = dataService.restore(safety, "safety");
    assertEquals("Second hunt", ((Map<String, Object>) restoredAgain.get("hunt")).get("title"));
    assertEquals(2, dogService.getDogTotal());
    assertEquals(3, dataService.listBackups().size(), "two safety copies in the same second get distinct names");
  }

  @Test
  void restoreRejectsFilesThatAreNotTrackHoundsDatabases() throws Exception {
    hunt("Kept", "1");
    Path text = Files.createTempFile("not-a-db", ".db");
    Files.writeString(text, "hello");
    TrackHoundsAPIException notSqlite = assertThrows(TrackHoundsAPIException.class, () -> dataService.restore(text, "notes.db"));
    assertTrue(notSqlite.getMessage().contains("not a TrackHounds database"));

    Path other = Files.createTempFile("other", ".db");
    Files.delete(other);
    try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + other); Statement statement = connection.createStatement()) {
      statement.executeUpdate("create table notes (id integer primary key, text varchar(255))");
    }
    TrackHoundsAPIException otherDb = assertThrows(TrackHoundsAPIException.class,
        () -> dataService.restoreUpload(new ByteArrayInputStream(Files.readAllBytes(other)), "other.db"));
    assertTrue(otherDb.getMessage().contains("not a TrackHounds database"));

    TrackHoundsAPIException empty = assertThrows(TrackHoundsAPIException.class,
        () -> dataService.restoreUpload(new ByteArrayInputStream("x".getBytes(StandardCharsets.UTF_8)), "x.db"));
    assertEquals("x.db is not a TrackHounds database.", empty.getMessage());

    assertEquals("Kept", huntService.getHunt().getTitle(), "a rejected restore changes nothing");
    assertTrue(dataService.listBackups().isEmpty(), "no safety copy is taken for a rejected file");
  }

  @Test
  @SuppressWarnings("unchecked")
  void restoreUpgradesAReleaseCandidateFile() throws Exception {
    hunt("Current", "1");
    Path legacy = Files.createTempFile("legacy", ".db");
    Files.delete(legacy);
    LegacySchemaMigrationTest.writeLegacyDatabase(legacy);

    Map<String, Object> result = dataService.restore(legacy, "legacy.db");
    assertEquals("Legacy hunt", ((Map<String, Object>) result.get("hunt")).get("title"));
    assertEquals("Legacy hunt", huntService.getHunt().getTitle());
    assertEquals(5, huntService.getHunt().getPointStep(), "columns added after the RC exist with their defaults");
    assertEquals(4, huntService.getHunt().getHuntDays());
    List<String> numbers = dogService.getDogs().stream().map(DogEntity::getNumber).toList();
    assertEquals(List.of("1", "2"), numbers);
    assertEquals(1, dogService.getScoresByDogNumber("1").size());
    assertTrue(dogService.getScoresByDogNumber("1").get(0).isCounted());
  }

  @Test
  @SuppressWarnings("unchecked")
  void pastHuntsCanBeArchivedOpenedAndDeleted() throws Exception {
    assertThrows(TrackHoundsAPIException.class, () -> dataService.archiveCurrentHunt(), "nothing to archive yet");

    hunt("Autumn classic", "1", "2");
    Map<String, Object> archived = dataService.archiveCurrentHunt();
    String file = (String) archived.get("file");
    assertTrue(file.startsWith("autumn-classic-"), file);
    assertEquals(1, dataService.listHunts().size());

    clearDatabase();
    hunt("Winter trial", "9");
    Map<String, Object> opened = dataService.openHunt(file);
    assertEquals("Autumn classic", huntService.getHunt().getTitle());
    assertEquals(2, dogService.getDogTotal());
    Map<String, Object> archivedCurrent = (Map<String, Object>) opened.get("archivedCurrent");
    assertNotNull(archivedCurrent, "the hunt that was open is archived before it is replaced");
    assertEquals("Winter trial", ((Map<String, Object>) archivedCurrent.get("hunt")).get("title"));
    assertEquals(2, dataService.listHunts().size());

    dataService.deleteHunt(file);
    assertEquals(1, dataService.listHunts().size());
    assertThrows(TrackHoundsAPIException.class, () -> dataService.openHunt(file));
    assertThrows(TrackHoundsAPIException.class, () -> dataService.openHunt("..\\trackhounds-test.db"));
  }

  @Test
  @SuppressWarnings("unchecked")
  void importedHuntFilesJoinTheLibraryWithoutOpening() throws Exception {
    hunt("Open hunt", "1");
    byte[] bytes = Files.readAllBytes(Path.of((String) dataService.backup().get("path")));
    clearDatabase();
    hunt("Still open", "5");

    Map<String, Object> imported = dataService.importHunt(new ByteArrayInputStream(bytes), "open-hunt.db");
    assertTrue(((String) imported.get("file")).startsWith("open-hunt-"));
    assertEquals("Open hunt", ((Map<String, Object>) imported.get("hunt")).get("title"));
    assertEquals("Still open", huntService.getHunt().getTitle(), "importing does not change the current hunt");
    assertEquals(1, dataService.listHunts().size());
  }

  @Test
  void downloadSnapshotIsAFreshCopy() throws Exception {
    hunt("Download me", "3");
    Path snapshot = dataService.snapshotForDownload();
    assertTrue(Files.size(snapshot) > 0);
    assertTrue(dataService.downloadName().matches("Download me \\d{4}-\\d{2}-\\d{2} \\d{2}-\\d{2}\\.db"), dataService.downloadName());
    Files.delete(snapshot);
    assertFalse(Files.exists(snapshot));
  }

  @Test
  void aHuntIsExportedStraightOntoAFlashDrive() throws Exception {
    hunt("Spring: Trial / \"A\"?", "1", "2");
    assertTrue(list(dataService.transfer(), "drives").isEmpty(), "no drive is plugged in");
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(TrackHoundsAPIException.class, () -> dataService.exportTo(drive.toString())).getStatus());

    plugInDrive();
    Map<String, Object> before = dataService.transfer();
    Map<String, Object> listed = list(before, "drives").get(0);
    String name = (String) before.get("exportName");
    assertEquals("flash-drive", listed.get("name"));
    assertTrue(((Number) listed.get("free")).longValue() > 0);
    assertTrue(name.matches("Spring Trial A \\d{4}-\\d{2}-\\d{2} \\d{2}-\\d{2}\\.db"), "a name Windows accepts, readable in a file list: " + name);
    assertTrue(list(before, "files").isEmpty());
    assertEquals(2, ((Map<?, ?>) before.get("current")).get("dogs"));

    Map<String, Object> exported = dataService.exportTo((String) listed.get("id"));
    Path file = Path.of((String) exported.get("path"));
    assertEquals(drive.resolve("TrackHounds"), file.getParent(), "in the drive's TrackHounds folder");
    assertTrue(file.getFileName().toString().startsWith("Spring Trial A "), file.toString());
    assertEquals("flash-drive", exported.get("drive"));
    assertEquals("Spring: Trial / \"A\"?", titleIn(exported));
    byte[] header = Files.readAllBytes(file);
    assertEquals(1, header[18], "one plain file: no write-ahead journal that would need a second file beside it");
    assertEquals(1, header[19]);

    // A second export within the minute does not overwrite the first.
    Path second = Path.of((String) dataService.exportTo((String) listed.get("id")).get("path"));
    assertFalse(second.equals(file));

    // Looking at the drive finds both, names the hunt in them, and leaves nothing else on the drive.
    Files.writeString(drive.resolve("notes.db"), "not a hunt");
    List<Map<String, Object>> found = list(dataService.transfer(), "files");
    assertEquals(2, found.size(), "the file that is no hunt is not listed");
    assertEquals("Spring: Trial / \"A\"?", titleIn(found.get(0)));
    assertEquals("flash-drive", found.get(0).get("drive"));
    assertEquals(false, found.get(0).get("newer"));
    try (Stream<Path> onDrive = Files.list(drive.resolve("TrackHounds"))) {
      assertEquals(2, onDrive.count(), "no journal files beside the hunts");
    }

    clearDatabase();
    assertEquals(HttpStatus.BAD_REQUEST, assertThrows(TrackHoundsAPIException.class, () -> dataService.exportTo(drive.toString())).getStatus(), "nothing to export");
  }

  @Test
  void aHuntFileOnADriveIsOpenedAndTheHuntThatWasOpenIsKept() throws Exception {
    // On the first computer.
    hunt("Carried hunt", "1", "2");
    plugInDrive();
    String path = (String) dataService.exportTo(drive.toString()).get("path");

    // On the second computer, which has a hunt of its own open.
    clearDatabase();
    deleteFiles(dataService.backupsDir());
    hunt("Open here", "9");

    Map<String, Object> kept = dataService.importFromDrive(path);
    assertEquals("Carried hunt", titleIn(kept));
    assertEquals("Open here", huntService.getHunt().getTitle(), "kept in past hunts without opening");
    assertEquals(1, dataService.listHunts().size());

    Map<String, Object> opened = dataService.openFromDrive(path);
    assertEquals("Carried hunt", titleIn(opened));
    assertEquals("Carried hunt", huntService.getHunt().getTitle());
    assertEquals(List.of("1", "2"), dogService.getDogs().stream().map(DogEntity::getNumber).toList());
    assertEquals(38.5, dogService.getDogByNumber("1").getPoints(), "the scores came with it");
    @SuppressWarnings("unchecked")
    Map<String, Object> archived = (Map<String, Object>) opened.get("archivedCurrent");
    assertEquals("Open here", titleIn(archived), "the hunt that was open is in past hunts");
    assertEquals(2, dataService.listHunts().size());
    assertEquals(1, dataService.listBackups().size(), "and in a safety copy");

    // Only files that were found on a drive can be named.
    Path elsewhere = Path.of((String) dataService.backup().get("path"));
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(TrackHoundsAPIException.class, () -> dataService.openFromDrive(elsewhere.toString())).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(TrackHoundsAPIException.class, () -> dataService.openFromDrive("\u0000")).getStatus());
    assertEquals(HttpStatus.NOT_FOUND, assertThrows(TrackHoundsAPIException.class, () -> dataService.importFromDrive(null)).getStatus());
  }

  @Test
  void aChosenFileIsLookedAtBeforeItIsOpened() throws Exception {
    hunt("In the file", "1", "2", "3");
    byte[] bytes = Files.readAllBytes(Path.of((String) dataService.backup().get("path")));
    clearDatabase();
    deleteFiles(dataService.backupsDir());
    hunt("Open here", "9");

    Map<String, Object> looked = dataService.inspect(new ByteArrayInputStream(bytes), "from-the-stick.db");
    assertEquals("In the file", titleIn(looked));
    assertEquals("from-the-stick.db", looked.get("file"));
    assertEquals(true, looked.get("readable"));
    assertEquals(false, looked.get("newer"));
    assertFalse(looked.containsKey("path"), "where the copy was looked at is nobody's business");
    assertEquals("Open here", huntService.getHunt().getTitle(), "looking changes nothing");
    assertTrue(dataService.listHunts().isEmpty());
    assertTrue(dataService.listBackups().isEmpty());

    TrackHoundsAPIException notAHunt = assertThrows(TrackHoundsAPIException.class,
        () -> dataService.inspect(new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), "notes.db"));
    assertEquals("notes.db is not a TrackHounds database.", notAHunt.getMessage());

    // A file that is refused leaves nothing behind: no copy of the open hunt in past hunts or backups.
    assertThrows(TrackHoundsAPIException.class, () -> dataService.openUpload(new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), "notes.db"));
    assertEquals("Open here", huntService.getHunt().getTitle());
    assertTrue(dataService.listHunts().isEmpty());
    assertTrue(dataService.listBackups().isEmpty());

    Map<String, Object> opened = dataService.openUpload(new ByteArrayInputStream(bytes), "from-the-stick.db");
    assertEquals("In the file", titleIn(opened));
    assertEquals("In the file", huntService.getHunt().getTitle());
    assertEquals(3, dogService.getDogTotal());
    assertEquals(1, dataService.listHunts().size(), "the hunt that was open went to past hunts");
  }

  @Test
  void aHuntOpenedOnANewInstallationLeavesNoEmptyCopiesBehind() throws Exception {
    hunt("First hunt on this computer", "1");
    byte[] bytes = Files.readAllBytes(Path.of((String) dataService.backup().get("path")));
    clearDatabase();
    deleteFiles(dataService.backupsDir());

    Map<String, Object> opened = dataService.openUpload(new ByteArrayInputStream(bytes), "first.db");
    assertEquals("First hunt on this computer", titleIn(opened));
    assertEquals("First hunt on this computer", huntService.getHunt().getTitle());
    assertNull(opened.get("archivedCurrent"), "no hunt was open, so none went to past hunts");
    assertNull(opened.get("safetyBackup"), "and there was nothing to make a safety copy of");
    assertTrue(dataService.listHunts().isEmpty());
    assertTrue(dataService.listBackups().isEmpty());
  }

  @Test
  void aFileFromANewerTrackHoundsIsRefused() throws Exception {
    hunt("From the future", "1");
    Path current = Path.of((String) dataService.backup().get("path"));
    plugInDrive();
    Files.createDirectories(drive.resolve("TrackHounds"));
    Path newer = fromANewerVersion(current, drive.resolve("TrackHounds").resolve("newer.db"));
    byte[] bytes = Files.readAllBytes(newer);
    clearDatabase();
    deleteFiles(dataService.backupsDir());
    hunt("Open here", "9");

    Map<String, Object> onDrive = list(dataService.transfer(), "files").get(0);
    assertEquals("From the future", titleIn(onDrive), "it is listed, so the page can say what is wrong with it");
    assertEquals(true, onDrive.get("newer"));
    assertEquals(true, dataService.inspect(new ByteArrayInputStream(bytes), "newer.db").get("newer"));

    for (org.junit.jupiter.api.function.Executable attempt : List.<org.junit.jupiter.api.function.Executable>of(
        () -> dataService.openFromDrive(newer.toString()),
        () -> dataService.importFromDrive(newer.toString()),
        () -> dataService.openUpload(new ByteArrayInputStream(bytes), "newer.db"),
        () -> dataService.restoreUpload(new ByteArrayInputStream(bytes), "newer.db"),
        () -> dataService.importHunt(new ByteArrayInputStream(bytes), "newer.db"))) {
      TrackHoundsAPIException refused = assertThrows(TrackHoundsAPIException.class, attempt);
      assertEquals(HttpStatus.BAD_REQUEST, refused.getStatus());
      assertEquals("newer.db was written by a newer version of TrackHounds. Update TrackHounds on this computer, then open the file again.", refused.getMessage());
    }
    assertEquals("Open here", huntService.getHunt().getTitle(), "nothing was replaced");
    assertTrue(dataService.listHunts().isEmpty(), "and nothing was put away for it");
    assertTrue(dataService.listBackups().isEmpty());
  }

  @Test
  void slugsAreFileSafe() {
    assertEquals("piedmont-spring-trial", DataService.slug("Piedmont Spring Trial"));
    assertEquals("hunt", DataService.slug("***"));
    assertEquals("hunt", DataService.slug(null));
    assertNull(null);
  }
}
