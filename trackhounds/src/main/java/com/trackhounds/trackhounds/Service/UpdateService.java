package com.trackhounds.trackhounds.Service;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.trackhounds.trackhounds.Config.TrackhoundsProperties;
import com.trackhounds.trackhounds.Desktop.DesktopLauncher;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;

/**
 * The updater: looks for a newer release, fetches its installer and has it
 * installed.
 * <p>
 * <b>Looking.</b> GitHub's "latest release" is asked when the page says so:
 * once after TrackHounds has started, unless that is switched off
 * ({@code <data>/settings.json}), and whenever Check for updates is clicked.
 * The request says nothing about the hunt or the computer. Without an answer
 * the look at start-up stays silent.
 * <p>
 * <b>Fetching.</b> Only on a click. The installer of the release goes to
 * {@code <data>/updates}; a download that breaks off goes on from where it
 * stopped. Before the file counts as ready its size and its SHA-256 are
 * compared with what GitHub lists for it.
 * <p>
 * <b>Installing.</b> Only on a click, and only over a copy the installer put
 * there ({@link InstalledCopy}). The program cannot be replaced while it runs,
 * so a backup is written, a small helper script is started and TrackHounds
 * closes; the helper waits for it to end, runs the installer and starts
 * TrackHounds again. What came of it is read at the next start
 * ({@code pending-update.json} and the helper's {@code update-result.txt}).
 * <p>
 * The window's WebKit cannot make HTTPS requests, so all of this is done here
 * and the page only asks how far it is.
 */
@Service
public class UpdateService {

  private static final Logger LOG = LoggerFactory.getLogger(UpdateService.class);

  /** GitHub's "latest release" address; pre-releases are not included. */
  static final String GITHUB_FEED = "https://api.github.com/repos/hctynch/trackhounds/releases/latest";
  /** Where the files of a release are fetched from; nothing else is accepted from GitHub's answer. */
  static final String GITHUB_DOWNLOADS = "https://github.com/hctynch/trackhounds/releases/download/";
  /** The pages of the project; a release page outside them is not linked to. */
  static final String GITHUB_PAGES = "https://github.com/hctynch/trackhounds/";
  /** The page a release is downloaded from by hand. */
  public static final String DOWNLOAD_PAGE = "https://github.com/hctynch/trackhounds/releases/latest";

  static final String FOLDER = "updates";
  static final String SETTINGS_FILE = "settings.json";
  static final String CHECK_AT_START = "checkForUpdatesAtStart";
  static final String PENDING_FILE = "pending-update.json";
  static final String RESULT_FILE = "update-result.txt";
  static final String HELPER_FILE = "install-update.cmd";
  static final String HELPER_LOG = "install-update.log";
  /** What the helper writes when the program did not close and the installer was not started. */
  static final String NOT_CLOSED = "not-closed";

  private static final Pattern INSTALLER_FILE = Pattern.compile("TrackHounds-[0-9A-Za-z.-]+\\.exe(\\.part)?");
  private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
  private static final Pattern VERSION = Pattern.compile("^v?(\\d+)(?:\\.(\\d+))?(?:\\.(\\d+))?(?:-([0-9A-Za-z.-]+))?");
  private static final Pattern WHATS_NEW = Pattern.compile("^#{1,6}\\s*what(?:'s|’s| is)\\s+new\\b.*$", Pattern.CASE_INSENSITIVE);
  private static final int MOST_HIGHLIGHTS = 8;
  private static final int LONGEST_HIGHLIGHT = 300;

  /** Where the updater stands; sent to the page in lower case. */
  public enum State {
    /** Nothing has been asked yet, or the last answer was no use. */
    IDLE,
    /** GitHub is being asked. */
    CHECKING,
    /** This copy is the latest release. */
    CURRENT,
    /** A newer release exists. */
    AVAILABLE,
    /** Its installer is being fetched. */
    DOWNLOADING,
    /** Its installer is here and whole. */
    READY,
    /** The helper is started and the program is closing. */
    INSTALLING
  }

  /** A file of a release: the installer. */
  record Asset(String name, long size, String sha256, String address) {
  }

  /** A release as GitHub lists it. */
  record Release(String version, String name, String url, String publishedAt, List<String> highlights, Asset installer) {
  }

  /** What went wrong, and at which step: check, download or install. */
  record Problem(String stage, String message) {
  }

  /** What came of the last update: updated or failed. */
  record Outcome(String outcome, String version, String from, String code, String message) {
  }

  /** Starts the helper script in a working folder; replaced in the tests. */
  @FunctionalInterface
  interface Starter {
    void start(List<String> command, Path directory) throws IOException;
  }

  private final TrackhoundsProperties properties;
  private final ObjectProvider<BuildProperties> buildProperties;
  private final ObjectProvider<DesktopLauncher> launcher;
  private final InstalledCopy installedCopy;
  private final DataService dataService;
  private final ApplicationContext context;
  private final ObjectMapper mapper;

  private final ExecutorService downloads = Executors.newSingleThreadExecutor(runnable -> daemon(runnable, "trackhounds-update-download"));
  private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(runnable -> daemon(runnable, "trackhounds-update-timer"));

  private final Object lock = new Object();
  private State state = State.IDLE;
  private Release release;
  private Problem problem;
  private Outcome outcome;
  private boolean later;
  private boolean askedAtStart;
  private boolean lookedForOutcome;
  private Instant checkedAt;
  private long received;
  private long total;
  private volatile boolean cancelled;
  private volatile Closeable transfer;
  private volatile long lastProgress;

  /** How long a download may stand still before it is given up; shorter in the tests. */
  Duration stallAfter = Duration.ofSeconds(60);
  /** Starts the helper. */
  Starter starter = UpdateService::startHelper;
  /** Closes the program once the helper is started; handed the version being installed. */
  Consumer<String> closer = this::close;
  /** How long the answer to "install" is given to reach the page before the program closes. */
  Duration closeAfter = Duration.ofMillis(1500);

  public UpdateService(TrackhoundsProperties properties, ObjectProvider<BuildProperties> buildProperties, ObjectProvider<DesktopLauncher> launcher,
      InstalledCopy installedCopy, DataService dataService, ApplicationContext context, ObjectMapper mapper) {
    this.properties = properties;
    this.buildProperties = buildProperties;
    this.launcher = launcher;
    this.installedCopy = installedCopy;
    this.dataService = dataService;
    this.context = context;
    this.mapper = mapper.copy().enable(SerializationFeature.INDENT_OUTPUT);
    timer.scheduleWithFixedDelay(this::watchDownload, 1, 1, TimeUnit.SECONDS);
  }

  private static Thread daemon(Runnable runnable, String name) {
    Thread thread = new Thread(runnable, name);
    thread.setDaemon(true);
    return thread;
  }

  // ---------------------------------------------------------------- status

  /** Where the updater stands, as the pages read it. Asks nobody. */
  public Map<String, Object> status() {
    lookForOutcome();
    var copy = installedCopy.find();
    Map<String, Object> status = new LinkedHashMap<>();
    status.put("currentVersion", currentVersion());
    status.put("checkAtStart", checkAtStart());
    status.put("canInstall", copy.isPresent());
    status.put("whyNot", installedCopy.whyNot());
    status.put("installMode", copy.map(location -> location.mode().name()).orElse(null));
    status.put("installFolder", copy.map(location -> location.folder().toString()).orElse(null));
    status.put("downloadPage", DOWNLOAD_PAGE);
    synchronized (lock) {
      status.put("state", state.name().toLowerCase(Locale.ROOT));
      status.put("checkedAt", checkedAt == null ? null : checkedAt.toString());
      status.put("later", later);
      status.put("release", release == null ? null : describe(release));
      status.put("download", state == State.DOWNLOADING ? Map.of("received", received, "total", total) : null);
      status.put("problem", problem == null ? null : Map.of("stage", problem.stage(), "message", problem.message()));
      status.put("result", outcome == null ? null : describe(outcome));
    }
    return status;
  }

  private static Map<String, Object> describe(Release release) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("version", plain(release.version()));
    map.put("name", release.name());
    map.put("url", release.url());
    map.put("publishedAt", release.publishedAt());
    map.put("highlights", release.highlights());
    map.put("installer", release.installer() != null);
    map.put("size", release.installer() == null ? null : release.installer().size());
    return map;
  }

  private static Map<String, Object> describe(Outcome outcome) {
    Map<String, Object> map = new LinkedHashMap<>();
    map.put("outcome", outcome.outcome());
    map.put("version", outcome.version());
    map.put("from", outcome.from());
    map.put("code", outcome.code());
    map.put("message", outcome.message());
    return map;
  }

  /** The version this copy is; null for a build without one (started from the sources). */
  String currentVersion() {
    String configured = properties.getUpdate().getCurrentVersion();
    if (configured != null && !configured.isBlank()) {
      return configured.trim();
    }
    BuildProperties build = buildProperties.getIfAvailable();
    return build == null ? null : build.getVersion();
  }

  // -------------------------------------------------------------- settings

  private Path settingsFile() {
    return dataDir().resolve(SETTINGS_FILE);
  }

  private Path dataDir() {
    Path dataDir = properties.getDataDir();
    return dataDir == null ? Path.of(".").toAbsolutePath() : dataDir;
  }

  /** Where installers are kept, as a whole path: the helper is handed it. */
  Path updatesDir() {
    return dataDir().toAbsolutePath().normalize().resolve(FOLDER);
  }

  private Map<String, Object> settings() {
    Path file = settingsFile();
    if (Files.isRegularFile(file)) {
      try {
        return mapper.readValue(Files.readString(file), new TypeReference<LinkedHashMap<String, Object>>() {
        });
      } catch (IOException | RuntimeException e) {
        LOG.warn("The settings in {} could not be read; the usual ones are used: {}", file, e.toString());
      }
    }
    return new LinkedHashMap<>();
  }

  /** Whether a new version is looked for when TrackHounds starts. On unless it was switched off. */
  public boolean checkAtStart() {
    return !Boolean.FALSE.equals(settings().get(CHECK_AT_START));
  }

  /** Switch the look at start-up on or off. Whatever else the settings file holds is kept. */
  public Map<String, Object> setCheckAtStart(boolean on) throws IOException {
    Map<String, Object> settings = settings();
    settings.put(CHECK_AT_START, on);
    Path file = settingsFile();
    Files.createDirectories(file.getParent());
    Files.writeString(file, mapper.writeValueAsString(settings));
    LOG.info("Looking for a new version at start-up is switched {}", on ? "on" : "off");
    return status();
  }

  // ----------------------------------------------------------------- check

  /**
   * Ask for the latest release.
   *
   * @param atStart the look a page asks for after TrackHounds has started: made
   *                once in the life of the program, not at all when it is
   *                switched off, and silent when nobody answers. Otherwise
   *                the click on Check for updates, which says what went wrong.
   */
  public Map<String, Object> check(boolean atStart) {
    State before;
    synchronized (lock) {
      if (atStart) {
        if (askedAtStart) {
          return status();
        }
        askedAtStart = true;
        if (!checkAtStart()) {
          return status();
        }
      }
      if (state == State.CHECKING || state == State.DOWNLOADING || state == State.INSTALLING) {
        return status();
      }
      before = state;
      state = State.CHECKING;
      if (!atStart && problem != null && "check".equals(problem.stage())) {
        problem = null;
      }
    }
    try {
      Release latest = fetchLatest();
      String current = currentVersion();
      Integer comparison = compareVersions(latest.version(), current);
      boolean whole = comparison != null && comparison > 0 && latest.installer() != null
          && verified(updatesDir().resolve(latest.installer().name()), latest.installer());
      synchronized (lock) {
        checkedAt = Instant.now();
        if (comparison == null) {
          state = State.IDLE;
          release = null;
          if (!atStart) {
            problem = new Problem("check", "The latest release is " + plain(latest.version())
                + (current == null ? "; this copy was started without a version of its own, so the two cannot be compared."
                    : "; it could not be compared with this version, " + current + "."));
          }
        } else if (comparison > 0) {
          if (release == null || !release.version().equals(latest.version())) {
            later = false;
          }
          release = latest;
          state = whole ? State.READY : State.AVAILABLE;
          if (problem != null && "check".equals(problem.stage())) {
            problem = null;
          }
          LOG.info("Version {} is available (this is {})", plain(latest.version()), current);
        } else {
          release = latest;
          state = State.CURRENT;
          problem = null;
          LOG.info("This is the latest version ({}; the latest release is {})", current, plain(latest.version()));
        }
      }
      if (comparison != null && comparison <= 0) {
        removeInstallers(null);
      }
    } catch (IOException | RuntimeException e) {
      LOG.info("The latest release could not be asked for: {}", e.toString());
      synchronized (lock) {
        state = before == State.CHECKING ? State.IDLE : before;
        if (!atStart) {
          problem = new Problem("check", e instanceof Answered answered ? answered.getMessage()
              : "GitHub could not be reached. Check the internet connection and try again.");
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      synchronized (lock) {
        state = before == State.CHECKING ? State.IDLE : before;
      }
    }
    return status();
  }

  /** The server answered, but not with what was asked for. */
  private static final class Answered extends IOException {
    private static final long serialVersionUID = 1L;

    Answered(String message) {
      super(message);
    }
  }

  private String feed() {
    String feed = properties.getUpdate().getFeed();
    return feed == null || feed.isBlank() ? GITHUB_FEED : feed.trim();
  }

  private static boolean isAddress(String text) {
    String lower = text.toLowerCase(Locale.ROOT);
    return lower.startsWith("http://") || lower.startsWith("https://");
  }

  private static HttpClient client() {
    return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
  }

  Release fetchLatest() throws IOException, InterruptedException {
    String feed = feed();
    if (!isAddress(feed)) {
      Path folder = Path.of(feed);
      return release(mapper.readTree(Files.readString(folder.resolve("latest.json"))), false, folder);
    }
    HttpRequest request = HttpRequest.newBuilder(URI.create(feed))
        .timeout(Duration.ofSeconds(10))
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "TrackHounds")
        .GET().build();
    HttpResponse<String> response = client().send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() != 200) {
      throw new Answered("GitHub answered " + response.statusCode() + ". Try again in a while.");
    }
    return release(mapper.readTree(response.body()), feed.equals(GITHUB_FEED), null);
  }

  /**
   * Read a release as GitHub lists it. The installer is the file named
   * {@code TrackHounds-<version>.exe}; it is only taken with a size and a
   * SHA-256 to compare the download with, and from GitHub only from the
   * project's own downloads.
   *
   * @param github whether the answer is GitHub's own
   * @param folder the folder the answer was read from, for a feed that is one
   */
  Release release(JsonNode json, boolean github, Path folder) throws IOException {
    String tag = json.path("tag_name").asText("").trim();
    if (tag.isEmpty() || !VERSION.matcher(tag).find()) {
      throw new Answered("The answer names no version.");
    }
    String expected = "TrackHounds-" + plain(tag) + ".exe";
    Asset installer = null;
    for (JsonNode asset : json.path("assets")) {
      if (!expected.equals(asset.path("name").asText(""))) {
        continue;
      }
      long size = asset.path("size").asLong(0);
      String digest = asset.path("digest").asText("").trim().toLowerCase(Locale.ROOT);
      String sha256 = digest.startsWith("sha256:") && SHA256.matcher(digest.substring(7)).matches() ? digest.substring(7) : null;
      String address = asset.path("browser_download_url").asText("").trim();
      if (folder != null && !isAddress(address)) {
        address = folder.resolve(address.isEmpty() ? expected : address).toString();
      }
      if (size <= 0 || sha256 == null) {
        LOG.info("{} is listed without a size or a SHA-256 to compare it with; it is left to the download page", expected);
      } else if (github && !address.startsWith(GITHUB_DOWNLOADS)) {
        LOG.info("{} is listed at an address outside the project's downloads; it is left to the download page", expected);
      } else {
        installer = new Asset(expected, size, sha256, address);
      }
    }
    String url = json.path("html_url").asText("").trim();
    if (url.isEmpty() || (github && !url.startsWith(GITHUB_PAGES))) {
      url = DOWNLOAD_PAGE;
    }
    return new Release(tag, json.path("name").asText(null), url, json.path("published_at").asText(null), highlights(json.path("body").asText("")), installer);
  }

  /**
   * What is new in a release, for the notice: the list items under the
   * heading "What is new" of its notes, as plain sentences.
   */
  static List<String> highlights(String notes) {
    List<String> items = new ArrayList<>();
    boolean inside = false;
    for (String line : (notes == null ? "" : notes).split("\\R")) {
      String text = line.trim();
      if (text.startsWith("#")) {
        inside = WHATS_NEW.matcher(text).matches();
        continue;
      }
      if (!inside || !(text.startsWith("- ") || text.startsWith("* "))) {
        continue;
      }
      String item = text.substring(2).trim()
          .replaceAll("\\[([^\\]]+)\\]\\([^)]*\\)", "$1")
          .replace("**", "").replace("`", "").trim();
      if (item.length() > LONGEST_HIGHLIGHT) {
        item = item.substring(0, LONGEST_HIGHLIGHT - 1).trim() + "…";
      }
      if (!item.isEmpty() && items.size() < MOST_HIGHLIGHTS) {
        items.add(item);
      }
    }
    return items;
  }

  // -------------------------------------------------------------- versions

  /** "v3.9.0" as "3.9.0". */
  static String plain(String version) {
    String text = version == null ? "" : version.trim();
    return text.startsWith("v") || text.startsWith("V") ? text.substring(1) : text;
  }

  /**
   * Compare two versions as the build and the release tags write them:
   * "3.0.0", "v3.1.0", "3.0.0-rc.1". A pre-release comes before the release it
   * precedes.
   *
   * @return negative when {@code a} is older than {@code b}, positive when it
   *         is newer, zero when they are the same; null when either is not a
   *         version
   */
  static Integer compareVersions(String a, String b) {
    Matcher left = VERSION.matcher(a == null ? "" : a.trim());
    Matcher right = VERSION.matcher(b == null ? "" : b.trim());
    if (!left.find() || !right.find()) {
      return null;
    }
    for (int group = 1; group <= 3; group++) {
      long x = left.group(group) == null ? 0 : Long.parseLong(left.group(group));
      long y = right.group(group) == null ? 0 : Long.parseLong(right.group(group));
      if (x != y) {
        return x < y ? -1 : 1;
      }
    }
    String preLeft = left.group(4);
    String preRight = right.group(4);
    if (preLeft == null && preRight == null) {
      return 0;
    }
    if (preLeft == null) {
      return 1;
    }
    if (preRight == null) {
      return -1;
    }
    String[] xs = preLeft.split("\\.");
    String[] ys = preRight.split("\\.");
    for (int i = 0; i < Math.max(xs.length, ys.length); i++) {
      if (i >= xs.length) {
        return -1;
      }
      if (i >= ys.length) {
        return 1;
      }
      boolean numeric = xs[i].matches("\\d+") && ys[i].matches("\\d+");
      if (numeric) {
        int byNumber = Long.compare(Long.parseLong(xs[i]), Long.parseLong(ys[i]));
        if (byNumber != 0) {
          return byNumber;
        }
      } else if (!xs[i].equals(ys[i])) {
        return xs[i].compareTo(ys[i]) < 0 ? -1 : 1;
      }
    }
    return 0;
  }

  // -------------------------------------------------------------- download

  /** Start fetching the installer of the release that was found. The page asks {@link #status()} how far it is. */
  public Map<String, Object> startDownload() {
    synchronized (lock) {
      if (state == State.DOWNLOADING || state == State.READY) {
        return status();
      }
      if (state != State.AVAILABLE || release == null) {
        throw refused("There is nothing to download. Check for updates first.");
      }
      if (release.installer() == null) {
        throw refused("This release lists no installer that can be fetched from here. Use the download page.");
      }
      if (installedCopy.find().isEmpty()) {
        throw refused("This copy of TrackHounds was not put here by the installer, so a new version cannot be installed over it from inside the program. Use the download page.");
      }
      Release wanted = release;
      state = State.DOWNLOADING;
      problem = null;
      cancelled = false;
      total = wanted.installer().size();
      received = partSize(wanted.installer());
      lastProgress = System.nanoTime();
      downloads.submit(() -> download(wanted));
    }
    return status();
  }

  /** Stop the download. What has arrived is kept, and the next download goes on from there. */
  public Map<String, Object> cancelDownload() {
    cancelled = true;
    closeTransfer();
    return status();
  }

  private long partSize(Asset asset) {
    try {
      Path part = part(asset);
      return Files.isRegularFile(part) ? Math.min(Files.size(part), asset.size()) : 0;
    } catch (IOException e) {
      return 0;
    }
  }

  private Path part(Asset asset) {
    return updatesDir().resolve(asset.name() + ".part");
  }

  private void download(Release wanted) {
    Asset asset = wanted.installer();
    Path target = updatesDir().resolve(asset.name());
    Path part = part(asset);
    try {
      Files.createDirectories(updatesDir());
      removeInstallers(asset.name());
      if (!verified(target, asset)) {
        fetch(asset, part);
        long size = Files.size(part);
        if (size < asset.size()) {
          throw new IOException("only " + size + " of " + asset.size() + " bytes arrived");
        }
        String sha256 = size == asset.size() ? sha256(part) : null;
        if (!asset.sha256().equals(sha256)) {
          Files.deleteIfExists(part);
          LOG.warn("{} is not the file that is listed (size {} for {}, SHA-256 {} for {}); deleted", asset.name(), size, asset.size(), sha256, asset.sha256());
          finish(wanted, State.AVAILABLE, new Problem("download",
              "The file that arrived is not the one GitHub lists for this release, so it was deleted and nothing was installed. Download it again, or use the download page."));
          return;
        }
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
      }
      LOG.info("{} is downloaded and matches its SHA-256", target);
      finish(wanted, State.READY, null);
    } catch (Stopped e) {
      LOG.info("The download of {} was stopped", asset.name());
      finish(wanted, State.AVAILABLE, null);
    } catch (IOException | RuntimeException e) {
      if (cancelled) {
        LOG.info("The download of {} was stopped", asset.name());
        finish(wanted, State.AVAILABLE, null);
        return;
      }
      LOG.warn("The download of {} broke off: {}", asset.name(), e.toString());
      finish(wanted, State.AVAILABLE, new Problem("download",
          "The download broke off" + (e instanceof Answered ? ": " + e.getMessage() : ".") + " Check the internet connection and download again: it goes on from where it stopped."));
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      finish(wanted, State.AVAILABLE, null);
    }
  }

  private void finish(Release wanted, State next, Problem found) {
    synchronized (lock) {
      if (state == State.DOWNLOADING && release == wanted) {
        state = next;
        problem = found;
      }
    }
  }

  /** The download was stopped on purpose. */
  private static final class Stopped extends IOException {
    private static final long serialVersionUID = 1L;
  }

  /** Bring {@code part} up to the whole file, going on from what is there. */
  private void fetch(Asset asset, Path part) throws IOException, InterruptedException {
    long have = Files.isRegularFile(part) ? Files.size(part) : 0;
    if (have > asset.size()) {
      Files.delete(part);
      have = 0;
    }
    if (have == asset.size()) {
      return;
    }
    if (!isAddress(asset.address())) {
      try (InputStream in = Files.newInputStream(Path.of(asset.address()))) {
        in.skipNBytes(have);
        copy(in, part, have);
      }
      return;
    }
    for (int attempt = 0; attempt < 2; attempt++) {
      HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(asset.address()))
          .header("Accept", "application/octet-stream")
          .header("User-Agent", "TrackHounds")
          .GET();
      if (have > 0) {
        request.header("Range", "bytes=" + have + "-");
      }
      HttpResponse<InputStream> response = client().send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
      try (InputStream in = response.body()) {
        int status = response.statusCode();
        if (status == 206 && have > 0) {
          LOG.info("The download of {} goes on from byte {} of {}", asset.name(), have, asset.size());
          copy(in, part, have);
          return;
        }
        if (status == 200) {
          if (have > 0) {
            LOG.info("The server sends {} from the beginning again; the {} bytes that were here are replaced", asset.name(), have);
          } else {
            LOG.info("Downloading {} ({} bytes)", asset.name(), asset.size());
          }
          copy(in, part, 0);
          return;
        }
        if (status == 416 && have > 0) {
          // What is here is not a beginning of the file any more: start again.
          Files.deleteIfExists(part);
          have = 0;
          continue;
        }
        throw new Answered("the server answered " + status);
      }
    }
    throw new Answered("the server would not send the file");
  }

  private void copy(InputStream in, Path part, long from) throws IOException {
    transfer = in;
    try (OutputStream out = from > 0 ? Files.newOutputStream(part, StandardOpenOption.WRITE, StandardOpenOption.APPEND)
        : Files.newOutputStream(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
      synchronized (lock) {
        received = from;
      }
      byte[] buffer = new byte[64 * 1024];
      int read;
      while ((read = in.read(buffer)) >= 0) {
        if (cancelled) {
          throw new Stopped();
        }
        out.write(buffer, 0, read);
        lastProgress = System.nanoTime();
        synchronized (lock) {
          received += read;
        }
      }
      if (cancelled) {
        throw new Stopped();
      }
    } finally {
      transfer = null;
    }
  }

  /** Give up a download that has stood still: the stream is closed, which ends the read with an error. */
  private void watchDownload() {
    boolean downloading;
    synchronized (lock) {
      downloading = state == State.DOWNLOADING;
    }
    if (downloading && transfer != null && System.nanoTime() - lastProgress > stallAfter.toNanos()) {
      LOG.warn("Nothing has arrived for {} s; the download is given up", stallAfter.toSeconds());
      closeTransfer();
    }
  }

  private void closeTransfer() {
    Closeable open = transfer;
    if (open != null) {
      try {
        open.close();
      } catch (IOException | RuntimeException ignored) {
        // The read ends either way.
      }
    }
  }

  /** Whether {@code file} is the installer as it is listed: the same size and the same SHA-256. */
  static boolean verified(Path file, Asset asset) {
    try {
      return asset != null && Files.isRegularFile(file) && Files.size(file) == asset.size() && asset.sha256().equals(sha256(file));
    } catch (IOException e) {
      return false;
    }
  }

  static String sha256(Path file) throws IOException {
    try (InputStream in = Files.newInputStream(file)) {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] buffer = new byte[1024 * 1024];
      int read;
      while ((read = in.read(buffer)) >= 0) {
        digest.update(buffer, 0, read);
      }
      return HexFormat.of().formatHex(digest.digest());
    } catch (NoSuchAlgorithmException e) {
      throw new IOException(e);
    }
  }

  /** Delete the installers in the updates folder, whole or begun, but for the one named {@code keep}. */
  private void removeInstallers(String keep) {
    Path dir = updatesDir();
    if (!Files.isDirectory(dir)) {
      return;
    }
    try (DirectoryStream<Path> files = Files.newDirectoryStream(dir)) {
      for (Path file : files) {
        String name = file.getFileName().toString();
        if (INSTALLER_FILE.matcher(name).matches() && (keep == null || !(name.equals(keep) || name.equals(keep + ".part")))) {
          Files.deleteIfExists(file);
          LOG.info("Removed {}", file);
        }
      }
    } catch (IOException | RuntimeException e) {
      LOG.info("The updates folder could not be tidied: {}", e.toString());
    }
  }

  // --------------------------------------------------------------- install

  /**
   * Install the downloaded release: a backup, the helper, and the program
   * closes. The answer still reaches the page; the helper takes it from there.
   */
  public Map<String, Object> install() {
    Release wanted;
    synchronized (lock) {
      if (state != State.READY || release == null || release.installer() == null) {
        throw refused("The new version is not downloaded yet.");
      }
      wanted = release;
    }
    InstalledCopy.Location copy = installedCopy.find().orElseThrow(
        () -> refused("This copy of TrackHounds was not put here by the installer, so a new version cannot be installed over it from inside the program. Use the download page."));
    String version = plain(wanted.version());
    Path dir = updatesDir();
    Path installer = dir.resolve(wanted.installer().name());
    if (!verified(installer, wanted.installer())) {
      synchronized (lock) {
        state = State.AVAILABLE;
        problem = new Problem("download", "The downloaded installer is not whole any more. Download it again.");
      }
      throw refused("The downloaded installer is not whole any more. Download it again.");
    }
    Path result = dir.resolve(RESULT_FILE);
    Path log = dir.resolve(HELPER_LOG);
    Path helper = helperFile();
    List<String> command = helperCommand(helper, ProcessHandle.current().pid(), installer, copy, result, log);
    for (String part : command) {
      if (part.indexOf('"') >= 0 || part.indexOf('%') >= 0) {
        throw refused("The folder TrackHounds is in has a % or a quotation mark in its name, which the installer cannot be handed from here. Use the download page.");
      }
    }
    try {
      dataService.backup("before update to " + version);
    } catch (IOException | SQLException | RuntimeException e) {
      LOG.warn("The backup before the update could not be written", e);
      throw new TrackHoundsAPIException(HttpStatus.INTERNAL_SERVER_ERROR, "The backup before the update could not be written, so nothing was installed.",
          Map.of("cause", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
    }
    try {
      Files.deleteIfExists(result);
      Files.deleteIfExists(log);
      Files.writeString(helper, HELPER_SCRIPT, StandardCharsets.US_ASCII);
      Map<String, Object> pending = new LinkedHashMap<>();
      pending.put("from", currentVersion());
      pending.put("to", version);
      pending.put("at", Instant.now().toString());
      Files.writeString(dir.resolve(PENDING_FILE), mapper.writeValueAsString(pending));
      starter.start(command, helper.getParent());
    } catch (IOException | RuntimeException e) {
      LOG.warn("The installer could not be started", e);
      try {
        Files.deleteIfExists(dir.resolve(PENDING_FILE));
      } catch (IOException ignored) {
        // Read as an update that did not finish at the next start, which it is.
      }
      throw new TrackHoundsAPIException(HttpStatus.INTERNAL_SERVER_ERROR, "The installer could not be started. Nothing was changed.",
          Map.of("cause", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
    }
    synchronized (lock) {
      state = State.INSTALLING;
      problem = null;
    }
    LOG.info("Installing version {} over {} ({}): the helper is started, TrackHounds closes", version, copy.folder(), copy.mode());
    timer.schedule(() -> closer.accept(version), closeAfter.toMillis(), TimeUnit.MILLISECONDS);
    return status();
  }

  /**
   * Where the helper script is written: the temporary folder, not the data
   * folder. While the installer runs, nothing of the helper may be in a folder
   * the installer could remove: not the script, not its working folder, and no
   * file it keeps open. (3.9.0 and 3.9.1 had all three in the updates folder,
   * which was inside the program's folder then, and the installer failed on
   * the helper's open log with code 1603.)
   */
  static Path helperFile() {
    return Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize().resolve(HELPER_FILE);
  }

  /**
   * The helper's command line: itself, the process to wait for, the installer,
   * how to run it, the folder, the program to start again, the result file,
   * the log, and the program in the folder the installer picks by itself (for
   * an update that moves the program there). "-" stands for nothing.
   */
  static List<String> helperCommand(Path helper, long pid, Path installer, InstalledCopy.Location copy, Path result, Path log) {
    return List.of(helper.toString(), String.valueOf(pid), installer.toString(), copy.mode().name(),
        copy.mode() == InstalledCopy.Mode.NAMED_FOLDER ? copy.folder().toString() : "-", copy.launcher().toString(), result.toString(), log.toString(),
        copy.usualLauncher() == null ? "-" : copy.usualLauncher().toString());
  }

  /** Start the helper with nothing of it tied to this process or to a file: its output is thrown away, it writes its log itself. */
  private static void startHelper(List<String> command, Path directory) throws IOException {
    Process process = new ProcessBuilder(command).directory(directory.toFile())
        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    process.getOutputStream().close();
  }

  private void close(String version) {
    DesktopLauncher desktop = launcher.getIfAvailable();
    if (desktop != null) {
      desktop.shutdown("update:" + version);
      return;
    }
    // Started without the desktop launcher (--server): the helper still waits for this process to end.
    Thread thread = new Thread(() -> System.exit(SpringApplication.exit(context, () -> 0)), "trackhounds-update-exit");
    thread.setDaemon(false);
    thread.start();
  }

  /**
   * The helper, a batch file: it runs under whatever script policy the
   * computer has, and it is handed everything it needs as arguments, so the
   * file itself holds no path. The lines end in CR LF, which {@code goto}
   * needs. Windows' own tools are called by their whole path: on a computer
   * where another program's {@code find} comes first on the PATH, the plain
   * name would run that one, and the helper would take TrackHounds for closed
   * while it still runs.
   * <p>
   * It keeps no file open: every line of its log is appended and the file
   * closed again, so that nothing of the helper stands in the installer's way.
   * After the installer it starts the program where it was; when an update
   * has moved the program to the folder the installer picks by itself, it
   * starts it there.
   */
  static final String HELPER_SCRIPT = String.join("\r\n",
      "@echo off",
      "rem TrackHounds update helper. TrackHounds writes and starts this file when an update is",
      "rem installed; it is not meant to be started by hand.",
      "rem   install-update.cmd <process id> <installer> <mode> <folder> <program> <result file> <log> <program in the usual folder>",
      "rem It waits until TrackHounds has closed, runs the installer, writes the code the installer",
      "rem ended with to the result file and starts TrackHounds again. It keeps no file open.",
      "setlocal enableextensions disabledelayedexpansion",
      "set \"APP_PID=%~1\"",
      "set \"INSTALLER=%~2\"",
      "set \"MODE=%~3\"",
      "set \"FOLDER=%~4\"",
      "set \"PROGRAM=%~5\"",
      "set \"RESULT=%~6\"",
      "set \"LOG=%~7\"",
      "set \"USUAL=%~8\"",
      "set \"SYS=%SystemRoot%\\System32\"",
      "set /a WAITED=0",
      ">>\"%LOG%\" echo Waiting for TrackHounds, process %APP_PID%, to close.",
      "",
      ":wait",
      "\"%SYS%\\tasklist.exe\" /FI \"PID eq %APP_PID%\" /NH 2>nul | \"%SYS%\\find.exe\" \"%APP_PID%\" >nul",
      "if errorlevel 1 goto closed",
      "if %WAITED% GEQ 90 goto stuck",
      "set /a WAITED+=1",
      "\"%SYS%\\ping.exe\" -n 2 127.0.0.1 >nul",
      "goto wait",
      "",
      ":stuck",
      ">>\"%LOG%\" echo TrackHounds, process %APP_PID%, did not close: the installer was not started.",
      ">\"%RESULT%\" echo " + NOT_CLOSED,
      "goto done",
      "",
      ":closed",
      ">>\"%LOG%\" echo TrackHounds has closed after %WAITED% s. Starting the installer, mode %MODE%.",
      "if /I \"%MODE%\"==\"PAGES\" goto pages",
      "if /I \"%MODE%\"==\"NAMED_FOLDER\" goto named",
      "start \"\" /wait \"%INSTALLER%\" /passive",
      "goto installed",
      ":named",
      "start \"\" /wait \"%INSTALLER%\" /passive INSTALLDIR=%FOLDER%",
      "goto installed",
      ":pages",
      "start \"\" /wait \"%INSTALLER%\"",
      ":installed",
      "set \"CODE=%ERRORLEVEL%\"",
      ">>\"%LOG%\" echo The installer ended with code %CODE%.",
      ">\"%RESULT%\" echo %CODE%",
      "if exist \"%PROGRAM%\" goto restart",
      "if exist \"%USUAL%\" goto moved",
      ">>\"%LOG%\" echo The program was not found afterwards, so it was not started again.",
      "goto done",
      ":moved",
      ">>\"%LOG%\" echo The program is in its usual folder now: \"%USUAL%\"",
      "set \"PROGRAM=%USUAL%\"",
      ":restart",
      "start \"\" \"%PROGRAM%\"",
      "",
      ":done",
      "endlocal",
      "");

  // --------------------------------------------------------------- outcome

  /**
   * What came of an update that was started before this start: read once,
   * from the note {@link #install()} left and the code the helper wrote. This
   * copy being the version that was to be installed is what says it worked.
   */
  private void lookForOutcome() {
    synchronized (lock) {
      if (lookedForOutcome) {
        return;
      }
      lookedForOutcome = true;
    }
    Path dir = updatesDir();
    Path pending = dir.resolve(PENDING_FILE);
    Path result = dir.resolve(RESULT_FILE);
    if (!Files.isRegularFile(pending)) {
      return;
    }
    Outcome found;
    try {
      Map<String, Object> note = mapper.readValue(Files.readString(pending), new TypeReference<LinkedHashMap<String, Object>>() {
      });
      String to = String.valueOf(note.get("to"));
      String from = note.get("from") == null ? null : String.valueOf(note.get("from"));
      String code = Files.isRegularFile(result) ? Files.readString(result).trim() : null;
      Integer comparison = compareVersions(currentVersion(), to);
      if (comparison != null && comparison >= 0) {
        found = new Outcome("updated", to, from, code, null);
        LOG.info("TrackHounds was updated from {} to {}", from, to);
      } else {
        found = new Outcome("failed", to, from, code, whyNotInstalled(code));
        LOG.warn("The update from {} to {} was not installed (the installer's code: {})", from, to, code);
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("The note of the last update in {} could not be read", pending, e);
      found = null;
    }
    try {
      Files.deleteIfExists(pending);
      Files.deleteIfExists(result);
    } catch (IOException e) {
      LOG.info("The notes of the last update could not be removed: {}", e.toString());
    }
    if (found != null && "updated".equals(found.outcome())) {
      removeInstallers(null);
      try {
        // 3.9.0 and 3.9.1 wrote the helper script into the updates folder; it has done its work.
        Files.deleteIfExists(dir.resolve(HELPER_FILE));
      } catch (IOException e) {
        LOG.info("The helper script of an earlier version could not be removed: {}", e.toString());
      }
    }
    synchronized (lock) {
      outcome = found;
    }
  }

  /** What the installer's code means, in a sentence. */
  static String whyNotInstalled(String code) {
    if (code == null || code.isBlank()) {
      return "The installer did not finish.";
    }
    return switch (code) {
      case NOT_CLOSED -> "TrackHounds did not close in time, so the installer was not started.";
      case "0", "3010" -> "The installer finished, but this is still the version from before.";
      case "1602" -> "The installation was cancelled.";
      case "1618" -> "Windows was installing something else at that moment.";
      case "1603" -> "The installer reported an error (code 1603).";
      default -> "The installer ended with code " + code + ".";
    };
  }

  /** The note about the last update has been read: it is not shown again. */
  public Map<String, Object> acknowledge() {
    synchronized (lock) {
      outcome = null;
    }
    return status();
  }

  /** Put the notice away until TrackHounds is started again. */
  public Map<String, Object> later() {
    synchronized (lock) {
      later = true;
    }
    return status();
  }

  private static TrackHoundsAPIException refused(String message) {
    return new TrackHoundsAPIException(HttpStatus.CONFLICT, message, Map.of("update", message));
  }
}
