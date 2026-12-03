package com.trackhounds.trackhounds.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.trackhounds.trackhounds.Config.TrackhoundsProperties;

/**
 * The flash drives plugged into this computer: where a hunt can be exported to
 * with one click, and where hunt files are looked for when one is imported.
 * <p>
 * A drive counts when Windows calls it removable, which is what USB sticks and
 * memory cards are. An external hard disk is a fixed drive to Windows and is
 * not listed; the pages offer "somewhere else" for those. Folders named in
 * {@code trackhounds.transfer.drives} are listed as if they were drives, for
 * trying this without one and for the tests.
 */
@Component
public class FlashDrives {

  private static final Logger LOG = LoggerFactory.getLogger(FlashDrives.class);

  /** How long all the drive letters together get to answer. A mapped network drive that is away can take much longer. */
  private static final long PROBE_MILLIS = 2000;
  /** A drive letter that did not answer is left alone for this long. */
  private static final long SKIP_MILLIS = 60_000;

  private static final ExecutorService PROBES = Executors.newCachedThreadPool(runnable -> {
    Thread thread = new Thread(runnable, "trackhounds-drive-probe");
    thread.setDaemon(true);
    return thread;
  });

  /**
   * A place a hunt file can be written to and read from.
   *
   * @param id        what the page sends back to name the drive (its root)
   * @param root      the top folder of the drive
   * @param name      what the page shows: the drive's label and letter, "KINGSTON (E:)"
   * @param freeBytes room left on it
   */
  public record Drive(String id, Path root, String name, long freeBytes) {
  }

  private final TrackhoundsProperties properties;
  private final Map<String, Long> skipUntil = new ConcurrentHashMap<>();

  public FlashDrives(TrackhoundsProperties properties) {
    this.properties = properties;
  }

  /** The drives that are plugged in right now, in drive-letter order, then the configured folders. */
  public List<Drive> list() {
    List<Drive> drives = new ArrayList<>();
    if (properties.getTransfer().isDetectDrives()) {
      drives.addAll(removable());
    }
    for (Path folder : properties.getTransfer().getDrives()) {
      if (folder != null && Files.isDirectory(folder)) {
        Path root = folder.toAbsolutePath().normalize();
        drives.add(new Drive(root.toString(), root, String.valueOf(root.getFileName()), root.toFile().getUsableSpace()));
      }
    }
    return drives;
  }

  private List<Drive> removable() {
    File[] roots = File.listRoots();
    List<Callable<Drive>> probes = new ArrayList<>();
    List<String> asked = new ArrayList<>();
    long now = System.currentTimeMillis();
    for (File root : roots == null ? new File[0] : roots) {
      String key = root.getPath();
      if (skipUntil.getOrDefault(key, 0L) > now) {
        continue;
      }
      asked.add(key);
      probes.add(() -> probe(root.toPath()));
    }
    List<Drive> found = new ArrayList<>();
    try {
      List<Future<Drive>> answers = PROBES.invokeAll(probes, PROBE_MILLIS, TimeUnit.MILLISECONDS);
      for (int i = 0; i < answers.size(); i++) {
        try {
          Drive drive = answers.get(i).get();
          if (drive != null) {
            found.add(drive);
          }
        } catch (CancellationException e) {
          // Did not answer in time: most likely a network drive that is not reachable.
          skipUntil.put(asked.get(i), now + SKIP_MILLIS);
          LOG.debug("Drive {} did not answer; left alone for a minute", asked.get(i));
        } catch (ExecutionException e) {
          LOG.debug("Drive {} could not be read", asked.get(i), e.getCause());
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return found;
  }

  /** The drive behind a root when it is a removable one with something in it; otherwise null. */
  private static Drive probe(Path root) {
    try {
      FileStore store = Files.getFileStore(root);
      if (!Boolean.TRUE.equals(attribute(store, "volume:isRemovable")) || Boolean.TRUE.equals(attribute(store, "volume:isCdrom"))) {
        return null;
      }
      String letter = root.toString().replace("\\", "").replace("/", "");
      String label = store.name();
      String name = (label == null || label.isBlank() ? "Flash drive" : label.trim()) + " (" + letter + ")";
      return new Drive(root.toString(), root, name, store.getUsableSpace());
    } catch (IOException | RuntimeException e) {
      // A card reader without a card, or a letter that is no volume.
      return null;
    }
  }

  /** A Windows volume attribute; null where the file system does not have it. */
  private static Object attribute(FileStore store, String name) {
    try {
      return store.getAttribute(name);
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }
}
