package com.trackhounds.trackhounds.Config;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The start-up path of every database file: empty, written by 3.0 before
 * schema versioning, written by a release candidate, or already current.
 */
class DatabaseMigrationTest {

  static final List<String> TABLES = List.of("hunt_entity", "judge_entity", "dogs", "days", "daily_score", "score", "scratch", "crosses", "award", "category_score", "unregistered_dog");

  /** The newest script in db/migration. Raise it when a script is added. */
  static final String CURRENT = "10";

  @TempDir
  Path temp;

  private static String url(Path file) {
    return "jdbc:sqlite:" + file;
  }

  @Test
  void createsTheSchemaInAnEmptyFile() throws Exception {
    Path database = temp.resolve("fresh.db");
    Path backups = temp.resolve("backups");

    assertTrue(DatabaseMigration.upgrade(url(database), backups));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      for (String table : TABLES) {
        assertTrue(LegacySchemaMigration.tableExists(connection, table), table);
      }
      assertAll("current version recorded, text dog numbers",
          () -> assertEquals(CURRENT, query(connection, "select max(cast(version as integer)) from flyway_schema_history where success = 1")),
          () -> assertEquals("varchar(255)", LegacySchemaMigration.columnType(connection, "dogs", "number")));
      assertAll("the application knows which version it writes and which a file is at",
          () -> assertEquals(Integer.parseInt(CURRENT), DatabaseMigration.latestVersion()),
          () -> assertEquals(Integer.parseInt(CURRENT), DatabaseMigration.versionOf(connection)),
          () -> assertFalse(DatabaseMigration.isNewer(connection)));
      // A file that a later TrackHounds has put a script of its own on.
      try (Statement statement = connection.createStatement()) {
        statement.executeUpdate("insert into flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) "
            + "select max(installed_rank) + 1, '" + (Integer.parseInt(CURRENT) + 1) + "', 'from a later version', 'SQL', 'V_later.sql', 0, 'test', installed_on, 0, 1 from flyway_schema_history");
      }
      assertTrue(DatabaseMigration.isNewer(connection));
    }
    try (Connection connection = DriverManager.getConnection(url(temp.resolve("before-versioning.db"))); Statement statement = connection.createStatement()) {
      statement.executeUpdate("create table dogs (number varchar(255))");
      assertEquals(0, DatabaseMigration.versionOf(connection), "a file from before schema versioning");
      assertFalse(DatabaseMigration.isNewer(connection));
    }
    // The file marked as newer is no longer needed; the rest of the test starts from a fresh one.
    Files.delete(database);
    assertTrue(DatabaseMigration.upgrade(url(database), backups));
    assertFalse(Files.isDirectory(backups), "an empty file has nothing to back up");
    assertFalse(DatabaseMigration.upgrade(url(database), backups), "a current database is left alone");
    assertFalse(Files.isDirectory(backups));
  }

  @Test
  void baselinesADatabaseWrittenBeforeSchemaVersioning() throws Exception {
    // A 3.0 database: the tables of version 1 with data in them, but no schema history.
    Path database = temp.resolve("three-oh.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Kept', 5)");
    }
    Path backups = temp.resolve("backups");

    assertTrue(DatabaseMigration.upgrade(url(database), backups));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertAll("baselined and upgraded without touching the data",
          () -> assertEquals(CURRENT, query(connection, "select max(cast(version as integer)) from flyway_schema_history where success = 1")),
          () -> assertEquals("Kept", query(connection, "select title from hunt_entity")));
    }
    assertEquals(1, backupsIn(backups), "one copy taken before the baseline");
    assertFalse(DatabaseMigration.upgrade(url(database), backups));
    assertEquals(1, backupsIn(backups), "no second copy when nothing is pending");
  }

  @Test
  void rewritesAReleaseCandidateDatabaseThenBaselines() throws Exception {
    Path database = temp.resolve("legacy.db");
    LegacySchemaMigrationTest.writeLegacyDatabase(database);
    Path backups = temp.resolve("backups");

    assertTrue(DatabaseMigration.upgrade(url(database), backups));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertAll("legacy layout gone, data kept, current version recorded",
          () -> assertEquals("varchar(255)", LegacySchemaMigration.columnType(connection, "dogs", "number")),
          () -> assertFalse(LegacySchemaMigration.tableExists(connection, "time_bucket_score")),
          () -> assertEquals("Legacy hunt", query(connection, "select title from hunt_entity")),
          () -> assertEquals("5", query(connection, "select point_step from hunt_entity")),
          () -> assertEquals("Rex", query(connection, "select name from dogs where number = '1'")),
          () -> assertEquals(CURRENT, query(connection, "select max(cast(version as integer)) from flyway_schema_history where success = 1")));
    }
    assertEquals(1, backupsIn(backups), "the legacy rewrite takes the copy; the baseline does not take a second one");
  }

  @Test
  void aRewrittenReleaseCandidateDatabaseHasExactlyTheBaselineSchema() throws Exception {
    // The restore tests found this the hard way: the rewrite used to keep "not null" on dog_number
    // and the default of an added column, so an upgraded file differed from a fresh one.
    Path legacy = temp.resolve("legacy.db");
    Path fresh = temp.resolve("fresh.db");
    LegacySchemaMigrationTest.writeLegacyDatabase(legacy);

    DatabaseMigration.upgrade(url(legacy), null);
    DatabaseMigration.upgrade(url(fresh), null);

    assertEquals(SchemaSnapshot.describe(url(fresh)), SchemaSnapshot.describe(url(legacy)));
    try (Connection connection = DriverManager.getConnection(url(legacy))) {
      assertAll("rows and ids survive the rebuild",
          () -> assertEquals("Legacy hunt", query(connection, "select title from hunt_entity")),
          () -> assertEquals("3", query(connection, "select id from score where dog_number = '1'")),
          () -> assertEquals("7|2", query(connection, "select daily_score_id || '|' || time_bucket from score where id = 3")),
          () -> assertEquals("Injured", query(connection, "select reason from scratch where id = 1")));
    }
  }

  @Test
  void version2TurnsExistingScoresIntoCrosses() throws Exception {
    // A 3.0 database with scores in it: the tables of V1 and no schema history.
    Path database = temp.resolve("with-scores.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Scored', 5)");
      // Entered in this order: judge 1 at 07:10 (dogs 5, 6, 7), judge 2 at 07:05 (dog 6), and on
      // day 2 judge 1 at 07:10 again (dog 5). Times are stored as milliseconds of the day.
      String insert = "insert into score (id, counted, day, dog_number, judge_number, points, time, time_bucket) values ";
      statement.executeUpdate(insert + "(10, 1, 1, '5', 1, 35, 25800000, 2)");
      statement.executeUpdate(insert + "(11, 1, 1, '6', 1, 30, 25800000, 2)");
      statement.executeUpdate(insert + "(12, 1, 1, '7', 1, 25, 25800000, 2)");
      statement.executeUpdate(insert + "(13, 0, 1, '6', 2, 35, 25500000, 1)");
      statement.executeUpdate(insert + "(14, 1, 2, '5', 1, 35, 25800000, 2)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertAll("one cross per day, judge and time, numbered in the order of entry",
          () -> assertEquals("3", query(connection, "select count(*) from crosses")),
          () -> assertEquals("1|1|25800000", query(connection, "select day || '|' || judge_number || '|' || time from crosses where id = 1")),
          () -> assertEquals("1|2|25500000", query(connection, "select day || '|' || judge_number || '|' || time from crosses where id = 2")),
          () -> assertEquals("2|1|25800000", query(connection, "select day || '|' || judge_number || '|' || time from crosses where id = 3")));
      assertAll("every score points at its cross and keeps its place in it",
          () -> assertEquals("0", query(connection, "select count(*) from score where cross_id is null")),
          () -> assertEquals("1|0", query(connection, "select cross_id || '|' || cross_position from score where id = 10")),
          () -> assertEquals("1|1", query(connection, "select cross_id || '|' || cross_position from score where id = 11")),
          () -> assertEquals("1|2", query(connection, "select cross_id || '|' || cross_position from score where id = 12")),
          () -> assertEquals("2|0", query(connection, "select cross_id || '|' || cross_position from score where id = 13")),
          () -> assertEquals("3|0", query(connection, "select cross_id || '|' || cross_position from score where id = 14")));
      assertAll("the hunt gets the new settings with their defaults",
          () -> assertEquals("0|15", query(connection, "select pack_scoring || '|' || pack_minimum_points from hunt_entity")),
          () -> assertEquals(null, query(connection, "select city from hunt_entity")),
          () -> assertEquals("0", query(connection, "select count(*) from award")));
    }
  }

  @Test
  void version3StoresTheLastCrossingOfEachDayCountedOrNot() throws Exception {
    // A hunt scored before the rule was confirmed: the day of dog 5 holds the time and points of its
    // last COUNTED crossing (07:10, 35), although the dog crossed again at 07:15 for 30 in the same
    // interval. Dog 6 has two crossings in different intervals; dog 7's day lost its only cross.
    Path database = temp.resolve("before-tie-rule.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Tied', 10)");
      String day = "insert into daily_score (id, associated_points, daily_score, last_cross, zero_interval, day_day, dog_number, score_order) values ";
      statement.executeUpdate(day + "(1, 35, 35, 25800000, 0, 1, '5', 0)");
      statement.executeUpdate(day + "(2, 20, 55, 27000000, 0, 1, '6', 0)");
      statement.executeUpdate(day + "(3, 0, 0, 0, 0, 1, '7', 0)");
      String score = "insert into score (id, counted, day, dog_number, judge_number, points, time, time_bucket, daily_score_id) values ";
      statement.executeUpdate(score + "(10, 1, 1, '5', 1, 35, 25800000, 1, 1)");
      statement.executeUpdate(score + "(11, 0, 1, '5', 2, 30, 26100000, 1, 1)");
      statement.executeUpdate(score + "(12, 1, 1, '6', 1, 35, 25800000, 1, 2)");
      statement.executeUpdate(score + "(13, 1, 1, '6', 1, 20, 27000000, 3, 2)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertAll("the last crossing is the latest one, whether it counted or not",
          () -> assertEquals("26100000|30", query(connection, "select last_cross || '|' || associated_points from daily_score where id = 1"),
              "dog 5: the uncounted 07:15 crossing is its last"),
          () -> assertEquals("27000000|20", query(connection, "select last_cross || '|' || associated_points from daily_score where id = 2"),
              "dog 6: already right, left as it was"),
          () -> assertEquals("0|0", query(connection, "select last_cross || '|' || associated_points from daily_score where id = 3"),
              "a day without crossings is not touched"));
      assertAll("nothing else about the scoring moved",
          () -> assertEquals("35|55|0", query(connection, "select group_concat(daily_score, '|') from (select daily_score from daily_score order by id)")),
          () -> assertEquals("1|0|1|1", query(connection, "select group_concat(counted, '|') from (select counted from score order by id)")));
    }
  }

  @Test
  void version4WorksOutEveryDogsPointsAgainWithTheHalfPointsKept() throws Exception {
    // A hunt scored while endurance was cut to whole points. Dog 5: 455 on day 1 and 730 on day 2,
    // stored as 455 + 45 + 730 + 146 = 1376. Dog 6: 33 on day 3, stored as 33 + 9 = 42. Dog 7 never scored.
    Path database = temp.resolve("whole-points.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Whole points', 0)");
      String dog = "insert into dogs (number, name, owner, points, scratched, stake) values ";
      statement.executeUpdate(dog + "('5', 'Five', 'Owner Five', 1376, 0, 0)");
      statement.executeUpdate(dog + "('6', 'Six', 'Owner Six', 42, 1, 0)");
      statement.executeUpdate(dog + "('7', 'Seven', 'Owner Seven', 0, 0, 0)");
      String day = "insert into daily_score (id, associated_points, daily_score, last_cross, zero_interval, day_day, dog_number, score_order) values ";
      statement.executeUpdate(day + "(1, 455, 455, 28800000, 1, 1, '5', 0)");
      statement.executeUpdate(day + "(2, 730, 730, 28800000, 1, 2, '5', 1)");
      statement.executeUpdate(day + "(3, 33, 33, 28800000, 1, 3, '6', 0)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertAll("points are speed and drive plus exact endurance",
          () -> assertEquals("1376.5", query(connection, "select points from dogs where number = '5'"), "455 + 45.5 + 730 + 146"),
          () -> assertEquals("42.9", query(connection, "select points from dogs where number = '6'"), "33 + 9.9; a scratch does not change what was earned"),
          () -> assertEquals("0.0", query(connection, "select points from dogs where number = '7'")),
          () -> assertEquals("float", LegacySchemaMigration.columnType(connection, "dogs", "points")));
      assertAll("everything else about the dogs is as it was, and the owner has a town and a state to fill in",
          () -> assertEquals("Five|Owner Five|0", query(connection, "select name || '|' || owner || '|' || scratched from dogs where number = '5'")),
          () -> assertEquals("1", query(connection, "select scratched from dogs where number = '6'")),
          () -> assertEquals("3", query(connection, "select count(*) from dogs")),
          () -> assertEquals("varchar(255)", LegacySchemaMigration.columnType(connection, "dogs", "owner_town")),
          () -> assertEquals("varchar(255)", LegacySchemaMigration.columnType(connection, "dogs", "owner_state")),
          () -> assertEquals(null, query(connection, "select owner_town from dogs where number = '5'")));
    }
  }

  @Test
  void version6GivesDogsARegistrationNumberAndCrossesTheirUnregisteredDogs() throws Exception {
    // A hunt from before either existed: a dog with a score, entered by 3.0.
    Path database = temp.resolve("before-registration-numbers.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Earlier', 5)");
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('5', 'Five', 'Owner Five', 35, 0, 0)");
      statement.executeUpdate("insert into score (id, counted, day, dog_number, judge_number, points, time, time_bucket) values (10, 1, 1, '5', 1, 35, 25800000, 2)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertAll("the dogs are as they were, with a registration number nobody has filled in yet",
          () -> assertEquals("varchar(255)", LegacySchemaMigration.columnType(connection, "dogs", "registration_number")),
          () -> assertEquals("Five|Owner Five", query(connection, "select name || '|' || owner from dogs where number = '5'")),
          () -> assertEquals(null, query(connection, "select registration_number from dogs where number = '5'")));
      assertAll("no cross has a number to check, because none was ever kept",
          () -> assertTrue(LegacySchemaMigration.tableExists(connection, "unregistered_dog")),
          () -> assertEquals("0", query(connection, "select count(*) from unregistered_dog")),
          () -> assertEquals("1", query(connection, "select count(*) from crosses")),
          () -> assertEquals("1|0", query(connection, "select cross_id || '|' || cross_position from score where id = 10")));
    }
  }

  @Test
  void version8GivesEveryHuntTheUsualEndurancePercentages() throws Exception {
    // A hunt set up before the percentages of days 3 and 4 could be chosen.
    Path database = temp.resolve("before-endurance-percent.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Earlier', 5)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      assertAll("the hunt keeps the rule it was scored by: 30 percent on day 3 and 40 on day 4",
          () -> assertEquals("INTEGER", LegacySchemaMigration.columnType(connection, "hunt_entity", "endurance_percent_day3")),
          () -> assertEquals("INTEGER", LegacySchemaMigration.columnType(connection, "hunt_entity", "endurance_percent_day4")),
          () -> assertEquals("Earlier|30|40", query(connection, "select title || '|' || endurance_percent_day3 || '|' || endurance_percent_day4 from hunt_entity where id = 1")));
      // A hunt written without the columns, as an older page or script would, has them too.
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (2, 'Later', 5)");
      assertEquals("30|40", query(connection, "select endurance_percent_day3 || '|' || endurance_percent_day4 from hunt_entity where id = 2"));
    }
  }

  @Test
  void version9LeavesEveryHuntOnItsNumberRanges() throws Exception {
    // A hunt set up before the stakes could go by evens and odds, with a dog of each stake.
    Path database = temp.resolve("before-evens-and-odds.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval, stake) values (1, 'Earlier', 5, 2)");
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('4', 'Four', 'Owner Four', 0, 0, 1)");
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('7', 'Seven', 'Owner Seven', 0, 0, 0)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      assertAll("the hunt goes by its number ranges as before, and no dog changed stake",
          () -> assertEquals("boolean", LegacySchemaMigration.columnType(connection, "hunt_entity", "stakes_by_even_odd")),
          () -> assertEquals("boolean", LegacySchemaMigration.columnType(connection, "hunt_entity", "even_numbers_derby")),
          () -> assertEquals("Earlier|0|0", query(connection, "select title || '|' || stakes_by_even_odd || '|' || even_numbers_derby from hunt_entity where id = 1")),
          () -> assertEquals("1", query(connection, "select stake from dogs where number = '4'")),
          () -> assertEquals("0", query(connection, "select stake from dogs where number = '7'")));
      // A hunt written without the columns, as an older page or script would, goes by its ranges too.
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (2, 'Later', 5)");
      assertEquals("0|0", query(connection, "select stakes_by_even_odd || '|' || even_numbers_derby from hunt_entity where id = 2"));
    }
  }

  @Test
  void version10LeavesEveryHuntOnBlocks() throws Exception {
    // A hunt scored before there were intervals: a dog's day with its speed and drive.
    Path database = temp.resolve("before-intervals.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval, stake) values (1, 'Earlier', 5, 0)");
      statement.executeUpdate("insert into days (day, start_time) values (1, '07:00:00')");
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('4', 'Four', 'Owner Four', 77, 0, 0)");
      statement.executeUpdate("insert into daily_score (id, associated_points, daily_score, zero_interval, day_day, dog_number) values (1, 35, 70, 0, 1, '4')");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      assertAll("the hunt is scored by blocks as before, and no score changed",
          () -> assertEquals("boolean", LegacySchemaMigration.columnType(connection, "hunt_entity", "interval_scoring")),
          () -> assertEquals("INTEGER", LegacySchemaMigration.columnType(connection, "daily_score", "interval_minutes")),
          () -> assertEquals("Earlier|5|0", query(connection, "select title || '|' || hunt_interval || '|' || interval_scoring from hunt_entity where id = 1")),
          () -> assertEquals("70|0", query(connection, "select daily_score || '|' || interval_minutes from daily_score where id = 1")),
          () -> assertEquals("77", query(connection, "select cast(points as integer) from dogs where number = '4'")));
      // A hunt and a day written without the columns, as an older page or script would, are on blocks too.
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (2, 'Later', 5)");
      statement.executeUpdate("insert into daily_score (id, associated_points, daily_score, zero_interval, day_day, dog_number) values (2, 0, 0, 0, 1, '4')");
      assertEquals("0", query(connection, "select interval_scoring from hunt_entity where id = 2"));
      assertEquals("0", query(connection, "select interval_minutes from daily_score where id = 2"));
    }
  }

  @Test
  void version7LeavesEveryDogWithoutTheOneDayOptionMark() throws Exception {
    // Dogs entered before the mark existed, one of them scratched.
    Path database = temp.resolve("before-one-day-option.db");
    writeThreeOhDatabase(database);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Earlier', 5)");
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('5', 'Five', 'Owner Five', 35, 0, 0)");
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('6', 'Six', 'Owner Six', 0, 1, 0)");
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));

    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      assertAll("the dogs are as they were, and none is a One Day Option until somebody ticks it",
          () -> assertEquals("boolean", LegacySchemaMigration.columnType(connection, "dogs", "one_day_option")),
          () -> assertEquals("Five|Owner Five|0|0", query(connection, "select name || '|' || owner || '|' || scratched || '|' || one_day_option from dogs where number = '5'")),
          () -> assertEquals("Six|1|0", query(connection, "select name || '|' || scratched || '|' || one_day_option from dogs where number = '6'")),
          () -> assertEquals("0", query(connection, "select count(*) from dogs where one_day_option <> 0")));
      // A dog written without the column, as an older page or script would, is not marked either.
      statement.executeUpdate("insert into dogs (number, name, owner, points, scratched, stake) values ('7', 'Seven', 'Owner Seven', 0, 0, 0)");
      assertEquals("0", query(connection, "select one_day_option from dogs where number = '7'"));
    }
  }

  @Test
  void resetDropsEverythingSoTheScriptsStartOver() throws Exception {
    Path database = temp.resolve("reset.db");
    DatabaseMigration.upgrade(url(database), null);
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      statement.executeUpdate("insert into hunt_entity (id, title, hunt_interval) values (1, 'Gone', 5)");
    }

    DatabaseMigration.reset(url(database));
    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertFalse(LegacySchemaMigration.tableExists(connection, "hunt_entity"));
    }

    assertTrue(DatabaseMigration.upgrade(url(database), null));
    try (Connection connection = DriverManager.getConnection(url(database))) {
      assertEquals("0", query(connection, "select count(*) from hunt_entity"));
    }
  }

  @Test
  void fileOfReadsTheSqliteUrl() {
    assertAll(
        () -> assertEquals(Path.of("C:/data/trackhounds.db").toAbsolutePath(), DatabaseMigration.fileOf("jdbc:sqlite:C:/data/trackhounds.db")),
        () -> assertEquals(Path.of("C:/data/x.db").toAbsolutePath(), DatabaseMigration.fileOf("jdbc:sqlite:C:/data/x.db?journal_mode=WAL")),
        () -> assertEquals(null, DatabaseMigration.fileOf("jdbc:sqlite::memory:")),
        () -> assertEquals(null, DatabaseMigration.fileOf("jdbc:h2:mem:test")));
  }

  /** An empty database as TrackHounds 3.0 left it: the tables of V1__baseline.sql and no schema history. */
  private static void writeThreeOhDatabase(Path database) throws Exception {
    try (Connection connection = DriverManager.getConnection(url(database)); Statement statement = connection.createStatement()) {
      for (var table : LegacySchemaMigration.baselineTables().entrySet()) {
        statement.executeUpdate("create table " + table.getKey() + " (" + table.getValue() + ")");
      }
    }
  }

  private static long backupsIn(Path dir) throws IOException {
    if (!Files.isDirectory(dir)) {
      return 0;
    }
    try (Stream<Path> files = Files.list(dir)) {
      return files.filter(file -> file.getFileName().toString().startsWith("trackhounds-before-upgrade-")).count();
    }
  }

  private static String query(Connection connection, String sql) throws SQLException {
    try (Statement statement = connection.createStatement(); ResultSet rows = statement.executeQuery(sql)) {
      return rows.next() ? rows.getString(1) : null;
    }
  }
}
