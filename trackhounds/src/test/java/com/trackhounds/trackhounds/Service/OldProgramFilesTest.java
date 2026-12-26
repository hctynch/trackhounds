package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What an earlier version of the program left in the data folder (found on
 * 2026-12-26: up to 3.9.1 the program was installed into the data folder, and
 * the installer does not always take all of the old version out of it). Only
 * what is recognisably the program is removed, and never the data.
 */
class OldProgramFilesTest {

  @TempDir
  Path temp;

  /** A data folder as 3.9.1 left it: the data, and the program among it. */
  private Path dataFolderWithTheOldProgram() throws IOException {
    Path data = temp.resolve("TrackHounds");
    write(data.resolve("trackhounds.db"), "the hunt");
    write(data.resolve("report-style.json"), "{}");
    write(data.resolve("settings.json"), "{}");
    write(data.resolve("backups").resolve("trackhounds-20261201.db"), "a backup");
    write(data.resolve("hunts").resolve("spring-trial.db"), "a past hunt");
    write(data.resolve("logs").resolve("trackhounds.log"), "a log");
    write(data.resolve("updates").resolve("install-update.log"), "a log");
    write(data.resolve("TrackHounds.exe"), "the launcher");
    write(data.resolve("app").resolve(".package"), "TrackHounds");
    write(data.resolve("app").resolve("splash.png"), "a picture");
    write(data.resolve("app").resolve("TrackHounds.cfg"), "[Application]");
    write(data.resolve("app").resolve("trackhounds-3.9.1.jar"), "the program");
    write(data.resolve("runtime").resolve("release"), "JAVA_VERSION=\"25\"");
    write(data.resolve("runtime").resolve("bin").resolve("java.dll"), "a library");
    write(data.resolve("runtime").resolve("lib").resolve("modules"), "the modules");
    return data;
  }

  private static void write(Path file, String text) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, text);
  }

  private static List<String> names(Path folder) throws IOException {
    try (var entries = Files.list(folder)) {
      return entries.map(path -> path.getFileName().toString()).sorted().toList();
    }
  }

  @Test
  void theOldProgramIsRemovedFromTheDataFolderAndTheDataStays() throws IOException {
    Path data = dataFolderWithTheOldProgram();

    List<String> removed = OldProgramFiles.clear(data, temp.resolve("TrackHoundsProgram"), "TrackHounds.exe");

    assertAll(
        () -> assertEquals(List.of("runtime (3 files, 0 MB)", "app (4 files, 0 MB)", "TrackHounds.exe"), removed),
        () -> assertEquals(List.of("backups", "hunts", "logs", "report-style.json", "settings.json", "trackhounds.db", "updates"), names(data)),
        () -> assertEquals("the hunt", Files.readString(data.resolve("trackhounds.db"))),
        () -> assertEquals("a backup", Files.readString(data.resolve("backups").resolve("trackhounds-20261201.db"))),
        () -> assertEquals("a past hunt", Files.readString(data.resolve("hunts").resolve("spring-trial.db"))),
        () -> assertEquals(List.of(), OldProgramFiles.clear(data, temp.resolve("TrackHoundsProgram"), "TrackHounds.exe"), "a second look finds nothing"));
  }

  @Test
  void aProgramThatRunsFromTheDataFolderIsLeftAlone() throws IOException {
    Path data = dataFolderWithTheOldProgram();

    List<String> itself = OldProgramFiles.clear(data, data, "TrackHounds.exe");
    List<String> inside = OldProgramFiles.clear(data, data.resolve("program"), "TrackHounds.exe");

    assertAll(
        () -> assertEquals(List.of(), itself, "the program does not remove itself"),
        () -> assertEquals(List.of(), inside),
        () -> assertTrue(Files.exists(data.resolve("runtime").resolve("release"))),
        () -> assertTrue(Files.exists(data.resolve("app").resolve("trackhounds-3.9.1.jar"))),
        () -> assertTrue(Files.exists(data.resolve("TrackHounds.exe"))),
        () -> assertEquals(List.of(), OldProgramFiles.clear(null, data, "TrackHounds.exe")),
        () -> assertEquals(List.of(), OldProgramFiles.clear(temp.resolve("no such folder"), temp, "TrackHounds.exe")));
  }

  @Test
  void onlyWhatIsRecognisablyTheProgramIsRemoved() throws IOException {
    Path data = temp.resolve("TrackHounds");
    write(data.resolve("trackhounds.db"), "the hunt");
    // Folders with the program's names that are somebody's own.
    write(data.resolve("runtime").resolve("notes.txt"), "not a Java runtime");
    write(data.resolve("app").resolve(".package"), "TrackHounds");
    write(data.resolve("app").resolve("my-hunts.xlsx"), "a file of the user's");
    Path other = temp.resolve("Other");
    write(other.resolve("app").resolve("TrackHounds.cfg"), "no .package beside it");
    write(other.resolve("TrackHounds.txt"), "not the launcher");

    List<String> removed = OldProgramFiles.clear(data, temp.resolve("TrackHoundsProgram"), "TrackHounds.exe");
    List<String> removedFromOther = OldProgramFiles.clear(other, temp.resolve("TrackHoundsProgram"), "TrackHounds.txt");

    assertAll(
        () -> assertEquals(List.of(), removed),
        () -> assertTrue(Files.exists(data.resolve("runtime").resolve("notes.txt")), "a folder named runtime that is no Java runtime stays"),
        () -> assertTrue(Files.exists(data.resolve("app").resolve("my-hunts.xlsx")), "an app folder with anything else in it stays whole"),
        () -> assertTrue(Files.exists(data.resolve("app").resolve(".package"))),
        () -> assertEquals(List.of(), removedFromOther),
        () -> assertTrue(Files.exists(other.resolve("app").resolve("TrackHounds.cfg"))),
        () -> assertTrue(Files.exists(other.resolve("TrackHounds.txt")), "only a launcher is removed by its name"),
        () -> assertFalse(OldProgramFiles.isJavaRuntime(data.resolve("runtime"))),
        () -> assertFalse(OldProgramFiles.isProgramFolder(data.resolve("app"))));
  }
}
