package com.trackhounds.trackhounds.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.trackhounds.trackhounds.Config.TrackhoundsProperties;

/**
 * Whether this copy of TrackHounds was put on the computer by its installer,
 * and where. Only such a copy can be updated from inside the program: the
 * installer replaces what Windows has registered, so run over a portable
 * folder or a jar started by hand it would install a second copy instead.
 * <p>
 * An installed copy is known by two things: it was started by the packaged
 * launcher ({@code -Dtrackhounds.launcher=jpackage}, which also names its own
 * path), and Windows lists the launcher's folder as the place a program is
 * installed in.
 */
@Component
public class InstalledCopy {

  private static final Logger LOG = LoggerFactory.getLogger(InstalledCopy.class);

  /** The uninstall entries of the user and of the computer; a copy installed for one user is found in either. */
  private static final List<String> UNINSTALL_KEYS = List.of(
      "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall",
      "HKLM\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall");

  /**
   * How the installer is run over a copy.
   */
  public enum Mode {
    /**
     * In the folder the installer picks by itself, {@code %LOCALAPPDATA%\TrackHoundsProgram}:
     * a progress bar and no questions. Also for a copy that has the data folder
     * inside its own folder, wherever that is: no folder is named, so the
     * installer puts the program where it belongs and the two come apart.
     */
    USUAL_FOLDER,
    /** In another folder, which the installer is told: a progress bar and no questions. */
    NAMED_FOLDER,
    /**
     * In another folder whose path has a space in it, which the installer
     * cannot be told on its command line: its pages are shown and the folder is
     * chosen there.
     */
    PAGES
  }

  /**
   * An installed copy.
   *
   * @param launcher      {@code TrackHounds.exe}
   * @param folder        the folder it is installed in
   * @param mode          how the installer is run over it
   * @param usualLauncher {@code TrackHounds.exe} in the folder the installer picks
   *                      by itself, where the program is after an update that
   *                      named no folder; null when that folder is not known
   */
  public record Location(Path launcher, Path folder, Mode mode, Path usualLauncher) {
  }

  private final TrackhoundsProperties properties;
  private volatile Optional<Location> found;
  private volatile String whyNot;

  public InstalledCopy(TrackhoundsProperties properties) {
    this.properties = properties;
  }

  /** Where this copy is installed; empty for a portable folder, a jar started by hand and anything not on Windows. */
  public Optional<Location> find() {
    Optional<Location> result = found;
    if (result == null) {
      synchronized (this) {
        result = found;
        if (result == null) {
          result = look();
          found = result;
        }
      }
    }
    return result;
  }

  /**
   * Why this copy cannot be updated from inside the program: {@code portable}
   * (the packaged program, but not installed), {@code development} (a jar, or
   * not Windows); null for an installed copy.
   */
  public String whyNot() {
    return find().isPresent() ? null : whyNot;
  }

  private Optional<Location> look() {
    Path assumed = properties.getUpdate().getAssumeInstalledAt();
    if (assumed != null) {
      Path folder = assumed.toAbsolutePath().normalize();
      LOG.info("Taking {} for the folder this copy is installed in (trackhounds.update.assume-installed-at)", folder);
      return Optional.of(location(folder.resolve("TrackHounds.exe"), folder));
    }
    Optional<Path> launcher = launcher(System.getProperty("os.name"), System.getProperty("trackhounds.launcher"), System.getProperty("jpackage.app-path"));
    if (launcher.isEmpty()) {
      whyNot = "development";
      return Optional.empty();
    }
    Path folder = launcher.get().getParent();
    if (!isRegistered(folder, registeredFolders(folder))) {
      LOG.info("{} is not a folder Windows has a program installed in: a portable copy, updated from the download page", folder);
      whyNot = "portable";
      return Optional.empty();
    }
    return Optional.of(location(launcher.get(), folder));
  }

  private Location location(Path launcher, Path folder) {
    Path usual = usualFolder(launcher, System.getenv("LOCALAPPDATA"));
    Mode mode = mode(folder, usual, properties.getDataDir());
    if (mode == Mode.USUAL_FOLDER && usual != null && !samePath(folder.toString(), usual.toString())) {
      LOG.info("The data folder {} is inside the program's folder {}: the next update names no folder, so the program goes to {}", properties.getDataDir(), folder, usual);
    }
    return new Location(launcher, folder, mode, usual == null ? null : usual.resolve(launcher.getFileName().toString()));
  }

  /** The packaged launcher this process was started by, when there is one. */
  static Optional<Path> launcher(String osName, String launcherKind, String appPath) {
    if (osName == null || !osName.toLowerCase(Locale.ROOT).startsWith("windows") || !"jpackage".equals(launcherKind)) {
      return Optional.empty();
    }
    String path = appPath;
    if (path == null || path.isBlank()) {
      path = ProcessHandle.current().info().command().orElse(null);
    }
    if (path == null || path.isBlank()) {
      return Optional.empty();
    }
    Path launcher = Path.of(path).toAbsolutePath().normalize();
    String name = launcher.getFileName().toString().toLowerCase(Locale.ROOT);
    if (!name.endsWith(".exe") || name.equals("java.exe") || name.equals("javaw.exe") || launcher.getParent() == null) {
      return Optional.empty();
    }
    return Optional.of(launcher);
  }

  /** What the installer adds to the program's name for its folder ({@code app.win.installDir} in pom.xml). */
  static final String PROGRAM_FOLDER_ENDING = "Program";

  /**
   * The folder the installer puts the program into by itself:
   * {@code %LOCALAPPDATA%\<name>Program}, the name being the launcher's
   * without its ending. Up to 3.9.1 it was {@code %LOCALAPPDATA%\<name>}, the
   * data folder itself.
   *
   * @return null when {@code %LOCALAPPDATA%} is not known
   */
  static Path usualFolder(Path launcher, String localAppData) {
    if (localAppData == null || localAppData.isBlank()) {
      return null;
    }
    String file = launcher.getFileName().toString();
    int dot = file.lastIndexOf('.');
    return Path.of(localAppData, (dot > 0 ? file.substring(0, dot) : file) + PROGRAM_FOLDER_ENDING);
  }

  /**
   * How the installer is run over a copy in {@code folder}.
   * <p>
   * A copy in the folder the installer picks by itself needs no folder named.
   * Neither is one named for a copy whose folder holds the data folder (as
   * every copy did up to 3.9.1): the installer removes the folder of the
   * version it replaces, so the program is let go to the usual folder, apart
   * from the data. Anywhere else the folder is named, which the installer's
   * command line can only take without a space in it.
   *
   * @param usualFolder {@link #usualFolder}, or null
   * @param dataDir     the data folder, or null
   */
  static Mode mode(Path folder, Path usualFolder, Path dataDir) {
    if (usualFolder != null && samePath(folder.toString(), usualFolder.toString())) {
      return Mode.USUAL_FOLDER;
    }
    if (dataDir != null && inside(dataDir, folder)) {
      return Mode.USUAL_FOLDER;
    }
    return folder.toString().chars().anyMatch(Character::isWhitespace) ? Mode.PAGES : Mode.NAMED_FOLDER;
  }

  /** Whether {@code path} is {@code folder} or lies inside it. */
  static boolean inside(Path path, Path folder) {
    String inner = trimmed(path.toAbsolutePath().normalize().toString()).toLowerCase(Locale.ROOT);
    String outer = trimmed(folder.toAbsolutePath().normalize().toString()).toLowerCase(Locale.ROOT);
    return inner.equals(outer) || inner.startsWith(outer.endsWith("\\") ? outer : outer + "\\");
  }

  /**
   * Whether one of the folders Windows answered with is {@code folder}.
   * Windows answers in the code page of its console, in which only the plain
   * letters are sure to arrive as they are: a folder written with those is
   * compared letter by letter, and for any other the search Windows made is
   * taken at its word.
   */
  static boolean isRegistered(Path folder, List<String> registered) {
    if (folder == null || registered.isEmpty()) {
      return false;
    }
    String path = folder.toString();
    if (path.chars().allMatch(c -> c < 128)) {
      return registered.stream().anyMatch(entry -> samePath(entry, path));
    }
    return true;
  }

  private static boolean samePath(String one, String other) {
    return trimmed(one).equalsIgnoreCase(trimmed(other));
  }

  private static String trimmed(String path) {
    String text = path.trim().replace('/', '\\');
    while (text.length() > 3 && text.endsWith("\\")) {
      text = text.substring(0, text.length() - 1);
    }
    return text;
  }

  /**
   * The folders Windows has a program installed in whose path holds
   * {@code folder}: the "InstallLocation" of its uninstall entries, searched by
   * Windows itself ({@code reg query <key> /s /f <folder> /d}).
   */
  private static List<String> registeredFolders(Path folder) {
    List<String> folders = new ArrayList<>();
    for (String key : UNINSTALL_KEYS) {
      try {
        Process process = new ProcessBuilder(windowsTool("reg.exe"), "query", key, "/s", "/f", trimmed(folder.toString()), "/d").redirectErrorStream(true).start();
        process.getOutputStream().close();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.ISO_8859_1))) {
          String line;
          while ((line = reader.readLine()) != null) {
            installLocation(line).ifPresent(folders::add);
          }
        }
        if (!process.waitFor(10, TimeUnit.SECONDS)) {
          process.destroyForcibly();
        }
      } catch (IOException | RuntimeException e) {
        LOG.info("The installed programs under {} could not be read: {}", key, e.toString());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    return folders;
  }

  /** A tool of Windows by its whole path, so that no program of the same name on the PATH is run in its place. */
  private static String windowsTool(String name) {
    String root = System.getenv("SystemRoot");
    return root == null || root.isBlank() ? name : Path.of(root, "System32", name).toString();
  }

  /** The folder in a line of {@code reg query} such as "    InstallLocation    REG_SZ    C:\Folder\". */
  static Optional<String> installLocation(String line) {
    String text = line == null ? "" : line.trim();
    if (!text.regionMatches(true, 0, "InstallLocation", 0, "InstallLocation".length())) {
      return Optional.empty();
    }
    int type = text.indexOf("REG_SZ");
    if (type < 0) {
      type = text.indexOf("REG_EXPAND_SZ");
      if (type < 0) {
        return Optional.empty();
      }
      type += "REG_EXPAND_SZ".length();
    } else {
      type += "REG_SZ".length();
    }
    String value = text.substring(type).trim();
    return value.isEmpty() ? Optional.empty() : Optional.of(value);
  }
}
