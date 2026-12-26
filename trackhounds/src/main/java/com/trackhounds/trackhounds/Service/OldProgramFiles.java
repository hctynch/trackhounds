package com.trackhounds.trackhounds.Service;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.trackhounds.trackhounds.Config.TrackhoundsProperties;

/**
 * Clears away what an earlier version of the program left in the data folder.
 * <p>
 * Up to 3.9.1 the program was installed into the data folder
 * ({@code %LOCALAPPDATA%\TrackHounds}). Since 3.9.2 it has a folder of its own,
 * and the installer takes the earlier version out of the data folder: its
 * launcher, its {@code app} folder and its {@code runtime} folder. It does not
 * always take all of it. The installer jpackage builds gives the same file the
 * same identity in every program it packages, so Windows leaves a file in
 * place when it believes another program still uses it: an entry of an earlier
 * TrackHounds that was never cleared, or any other program packaged the same
 * way. About a hundred megabytes of Java runtime can stay behind in the data
 * folder that way.
 * <p>
 * So when the program runs from its own folder, it removes those three from
 * the data folder at start-up, and only what is recognisably the program: a
 * {@code runtime} folder that is a Java runtime, an {@code app} folder that
 * holds nothing but what the installer puts there, and the launcher by its
 * name. Nothing else in the data folder is looked at.
 */
@Component
public class OldProgramFiles {

  private static final Logger LOG = LoggerFactory.getLogger(OldProgramFiles.class);

  private final TrackhoundsProperties properties;
  private final InstalledCopy installedCopy;

  public OldProgramFiles(TrackhoundsProperties properties, InstalledCopy installedCopy) {
    this.properties = properties;
    this.installedCopy = installedCopy;
  }

  /** Once the program is up, out of the way of the start. */
  @EventListener
  public void onReady(ApplicationReadyEvent event) {
    Thread thread = new Thread(() -> {
      try {
        installedCopy.find().ifPresent(copy -> {
          List<String> removed = clear(properties.getDataDir(), copy.folder(), copy.launcher().getFileName().toString());
          if (!removed.isEmpty()) {
            LOG.info("Removed what an earlier version of the program left in the data folder {}: {}", properties.getDataDir(), String.join(", ", removed));
          }
        });
      } catch (RuntimeException e) {
        LOG.warn("The data folder could not be looked through for files of an earlier version of the program: {}", e.toString());
      }
    }, "trackhounds-old-program-files");
    thread.setDaemon(true);
    thread.start();
  }

  /**
   * Remove the launcher, the {@code app} folder and the {@code runtime} folder
   * of an earlier version from the data folder.
   *
   * @param dataDir       the data folder
   * @param programFolder the folder the program runs from: nothing is removed
   *                      when that is the data folder or inside it
   * @param launcherName  the launcher's file name, {@code TrackHounds.exe}
   * @return what was removed, for the log
   */
  static List<String> clear(Path dataDir, Path programFolder, String launcherName) {
    List<String> removed = new ArrayList<>();
    if (dataDir == null || programFolder == null || !Files.isDirectory(dataDir) || InstalledCopy.inside(programFolder, dataDir)) {
      return removed;
    }
    Path runtime = dataDir.resolve("runtime");
    if (isJavaRuntime(runtime)) {
      removeTree(runtime, "runtime", removed);
    }
    Path app = dataDir.resolve("app");
    if (isProgramFolder(app)) {
      removeTree(app, "app", removed);
    }
    Path launcher = dataDir.resolve(launcherName);
    if (launcherName.toLowerCase(Locale.ROOT).endsWith(".exe") && Files.isRegularFile(launcher, LinkOption.NOFOLLOW_LINKS)) {
      try {
        Files.delete(launcher);
        removed.add(launcherName);
      } catch (IOException e) {
        LOG.info("{} could not be removed: {}", launcher, e.toString());
      }
    }
    return removed;
  }

  /** A folder is a Java runtime when it has the {@code release} file of one and its {@code bin} folder. */
  static boolean isJavaRuntime(Path folder) {
    return Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS) && Files.isRegularFile(folder.resolve("release")) && Files.isDirectory(folder.resolve("bin"));
  }

  /**
   * A folder is the program's {@code app} folder when it holds the installer's
   * {@code .package} mark and nothing but what the installer puts there: that
   * mark, the splash picture, the launcher's settings and the program's jar.
   */
  static boolean isProgramFolder(Path folder) {
    if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS) || !Files.isRegularFile(folder.resolve(".package"))) {
      return false;
    }
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
      for (Path entry : entries) {
        String name = entry.getFileName().toString().toLowerCase(Locale.ROOT);
        boolean known = name.equals(".package") || name.equals("splash.png") || name.endsWith(".cfg") || (name.startsWith("trackhounds-") && name.endsWith(".jar"));
        if (!known || !Files.isRegularFile(entry, LinkOption.NOFOLLOW_LINKS)) {
          return false;
        }
      }
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  private static void removeTree(Path root, String name, List<String> removed) {
    long[] count = { 0, 0 };
    try {
      Files.walkFileTree(root, new SimpleFileVisitor<Path>() {
        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
          count[0]++;
          count[1] += attributes.size();
          file.toFile().setWritable(true);
          Files.delete(file);
          return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
          Files.delete(dir);
          return FileVisitResult.CONTINUE;
        }
      });
      removed.add(name + " (" + count[0] + " files, " + (count[1] / (1024 * 1024)) + " MB)");
    } catch (IOException e) {
      LOG.info("{} could not be removed whole: {}", root, e.toString());
      if (count[0] > 0) {
        removed.add(name + " (in part: " + count[0] + " files)");
      }
    }
  }
}
