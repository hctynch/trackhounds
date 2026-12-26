package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.trackhounds.trackhounds.Config.TrackhoundsProperties;
import com.trackhounds.trackhounds.Desktop.DesktopLauncher;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;

/**
 * The updater (iteration 22, asked for on 2026-12-25): a look for a newer
 * release when TrackHounds starts, the installer fetched on a click and
 * compared with what the release lists, and the installer run by a helper
 * once the program has closed. A made-up release stands in for GitHub: a
 * folder with the answer and the installer in it, or a small server on this
 * computer where the way a download goes wrong matters. Nothing here asks
 * GitHub, and no installer is run.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UpdateServiceTest {

  @Autowired
  private TrackhoundsProperties properties;
  @Autowired
  private ObjectProvider<BuildProperties> buildProperties;
  @Autowired
  private ObjectProvider<DesktopLauncher> launcher;
  @Autowired
  private DataService dataService;
  @Autowired
  private ApplicationContext context;
  @Autowired
  private ObjectMapper mapper;
  @Autowired
  private MockMvc mvc;

  /** The folder that stands in for GitHub. */
  private Path feed;
  /** The folder taken for the one TrackHounds is installed in. */
  private Path installed;
  private final List<List<String>> started = new CopyOnWriteArrayList<>();
  private final List<Path> startedIn = new CopyOnWriteArrayList<>();
  private final List<String> closed = new CopyOnWriteArrayList<>();
  private HttpServer server;

  @BeforeEach
  void setUp() throws IOException {
    feed = properties.getDataDir().resolve("update-feed");
    installed = properties.getDataDir().resolve("installed").resolve("TrackHounds");
    clean();
    Files.createDirectories(feed);
    Files.createDirectories(installed);
    properties.getUpdate().setFeed(feed.toString());
    properties.getUpdate().setAssumeInstalledAt(installed);
  }

  @AfterEach
  void tearDown() throws IOException {
    if (server != null) {
      server.stop(0);
      server = null;
    }
    properties.getUpdate().setFeed("");
    properties.getUpdate().setCurrentVersion("");
    properties.getUpdate().setAssumeInstalledAt(null);
    clean();
  }

  private void clean() throws IOException {
    for (String name : List.of("update-feed", "installed", UpdateService.FOLDER)) {
      deleteTree(properties.getDataDir().resolve(name));
    }
    Files.deleteIfExists(properties.getDataDir().resolve(UpdateService.SETTINGS_FILE));
    Path backups = dataService.backupsDir();
    if (Files.isDirectory(backups)) {
      try (Stream<Path> files = Files.list(backups)) {
        for (Path file : files.filter(path -> path.getFileName().toString().contains("before-update")).toList()) {
          Files.deleteIfExists(file);
        }
      }
    }
  }

  private static void deleteTree(Path root) throws IOException {
    if (!Files.exists(root)) {
      return;
    }
    try (Stream<Path> paths = Files.walk(root)) {
      for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
        Files.deleteIfExists(path);
      }
    }
  }

  /** An updater of its own for each test: the one of the application remembers what it was asked. */
  private UpdateService updater(String currentVersion) {
    properties.getUpdate().setCurrentVersion(currentVersion);
    UpdateService updater = new UpdateService(properties, buildProperties, launcher, new InstalledCopy(properties), dataService, context, mapper);
    updater.starter = (command, directory) -> {
      started.add(command);
      startedIn.add(directory);
    };
    updater.closer = closed::add;
    updater.closeAfter = Duration.ZERO;
    return updater;
  }

  private static byte[] installerBytes(int length) {
    byte[] bytes = new byte[length];
    new Random(22).nextBytes(bytes);
    return bytes;
  }

  private static String sha256(byte[] bytes) throws IOException {
    Path file = Files.createTempFile("trackhounds-update-test", ".bin");
    try {
      Files.write(file, bytes);
      return UpdateService.sha256(file);
    } finally {
      Files.deleteIfExists(file);
    }
  }

  /** A release as GitHub lists it, with the installer at {@code address}. */
  private Map<String, Object> release(String version, long size, String sha256, String address) {
    Map<String, Object> installer = new LinkedHashMap<>();
    installer.put("name", "TrackHounds-" + version + ".exe");
    installer.put("size", size);
    installer.put("digest", "sha256:" + sha256);
    installer.put("browser_download_url", address);
    Map<String, Object> portable = new LinkedHashMap<>();
    portable.put("name", "TrackHounds-" + version + "-win-portable.zip");
    portable.put("size", 5);
    portable.put("digest", "sha256:" + "0".repeat(64));
    portable.put("browser_download_url", "https://github.com/hctynch/trackhounds/releases/download/v" + version + "/TrackHounds-" + version + "-win-portable.zip");
    Map<String, Object> release = new LinkedHashMap<>();
    release.put("tag_name", "v" + version);
    release.put("name", "TrackHounds " + version);
    release.put("html_url", "https://github.com/hctynch/trackhounds/releases/tag/v" + version);
    release.put("published_at", "2026-12-26T12:00:00Z");
    release.put("body", String.join("\n",
        "## TrackHounds " + version,
        "",
        "### What is new",
        "",
        "- **An updater.** TrackHounds looks for a new version when it starts and installs it on a click.",
        "- The notice can be put away with `Later`, see the [guide](https://example.org/guide).",
        "",
        "### Download Instructions (Windows)",
        "",
        "- **Installer**: download the file and run it.",
        ""));
    release.put("assets", List.of(portable, installer));
    return release;
  }

  /** Put a release into the folder that stands in for GitHub. */
  private byte[] publish(String version, int length) throws IOException {
    byte[] bytes = installerBytes(length);
    Files.write(feed.resolve("TrackHounds-" + version + ".exe"), bytes);
    Files.writeString(feed.resolve("latest.json"), mapper.writeValueAsString(release(version, length, sha256(bytes), "TrackHounds-" + version + ".exe")));
    return bytes;
  }

  private static String state(UpdateService updater) {
    return (String) updater.status().get("state");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> part(Map<String, Object> status, String key) {
    return (Map<String, Object>) status.get(key);
  }

  /** Wait until the download has ended, one way or the other. */
  private static Map<String, Object> afterDownload(UpdateService updater) throws InterruptedException {
    for (int i = 0; i < 400 && "downloading".equals(state(updater)); i++) {
      Thread.sleep(25);
    }
    return updater.status();
  }

  // ------------------------------------------------------------- versions

  @Test
  void versionsCompareAsTheTagsAreWritten() {
    assertAll(
        () -> assertTrue(UpdateService.compareVersions("v3.9.0", "3.8.0") > 0),
        () -> assertTrue(UpdateService.compareVersions("3.8.0", "v3.9.0") < 0),
        () -> assertEquals(0, UpdateService.compareVersions("v3.8.0", "3.8.0")),
        () -> assertTrue(UpdateService.compareVersions("3.10.0", "3.9.0") > 0, "ten comes after nine"),
        () -> assertTrue(UpdateService.compareVersions("3.2.1", "3.2.0") > 0),
        () -> assertTrue(UpdateService.compareVersions("4.0.0", "3.99.99") > 0),
        () -> assertEquals(0, UpdateService.compareVersions("3.9", "3.9.0")),
        () -> assertTrue(UpdateService.compareVersions("3.0.0-rc.1", "3.0.0") < 0, "a pre-release comes before its release"),
        () -> assertTrue(UpdateService.compareVersions("3.0.0", "3.0.0-rc5") > 0),
        () -> assertTrue(UpdateService.compareVersions("3.0.0-rc.2", "3.0.0-rc.1") > 0),
        () -> assertTrue(UpdateService.compareVersions("3.0.0-rc.10", "3.0.0-rc.2") > 0),
        () -> assertTrue(UpdateService.compareVersions("3.0.0-rc", "3.0.0-rc.1") < 0),
        () -> assertNull(UpdateService.compareVersions("3.9.0", "development")),
        () -> assertNull(UpdateService.compareVersions("3.9.0", null)),
        () -> assertEquals("3.9.0", UpdateService.plain("v3.9.0")));
  }

  @Test
  void whatIsNewIsTheListUnderItsHeading() {
    String notes = String.join("\r\n",
        "## TrackHounds 3.9.0",
        "- not under the heading",
        "### What is new",
        "",
        "- **An updater.** Installs a new version on a click.",
        "* A notice on Home, see the [guide](https://example.org/guide) and `Later`.",
        "A sentence that is no list item.",
        "### Download Instructions (Windows)",
        "- **Installer**: download the file.",
        "## What's Changed",
        "- a line GitHub wrote");
    assertAll(
        () -> assertEquals(List.of("An updater. Installs a new version on a click.", "A notice on Home, see the guide and Later."),
            UpdateService.highlights(notes), "the list under the heading, as plain sentences, and nothing GitHub adds below"),
        () -> assertEquals(List.of("one thing"), UpdateService.highlights("## What's new\n- one thing")),
        () -> assertEquals(List.of(), UpdateService.highlights("## TrackHounds 3.8.0\n\n- no heading says what is new")),
        () -> assertEquals(List.of(), UpdateService.highlights(null)),
        () -> assertEquals(8, UpdateService.highlights("### What is new\n" + "- one more thing\n".repeat(20)).size(), "a long list is cut"));
  }

  // -------------------------------------------------------- reading GitHub

  @Test
  void fromGitHubOnlyTheProjectsOwnDownloadIsTaken() throws IOException {
    UpdateService updater = updater("3.8.0");
    String digest = "ab".repeat(32);
    String own = UpdateService.GITHUB_DOWNLOADS + "v3.9.0/TrackHounds-3.9.0.exe";

    UpdateService.Release listed = updater.release(mapper.valueToTree(release("3.9.0", 1234, digest, own)), true, null);
    UpdateService.Release elsewhere = updater.release(mapper.valueToTree(release("3.9.0", 1234, digest, "https://example.org/TrackHounds-3.9.0.exe")), true, null);

    Map<String, Object> noDigest = release("3.9.0", 1234, digest, own);
    @SuppressWarnings("unchecked")
    Map<String, Object> installer = ((List<Map<String, Object>>) noDigest.get("assets")).get(1);
    installer.remove("digest");
    UpdateService.Release withoutDigest = updater.release(mapper.valueToTree(noDigest), true, null);

    Map<String, Object> strangePage = release("3.9.0", 1234, digest, own);
    strangePage.put("html_url", "https://example.org/release");
    UpdateService.Release otherPage = updater.release(mapper.valueToTree(strangePage), true, null);

    JsonNode nameless = mapper.readTree("{\"name\":\"no tag\"}");

    assertAll(
        () -> assertEquals("v3.9.0", listed.version()),
        () -> assertEquals(new UpdateService.Asset("TrackHounds-3.9.0.exe", 1234, digest, own), listed.installer(),
            "the installer, not the portable zip beside it"),
        () -> assertEquals("https://github.com/hctynch/trackhounds/releases/tag/v3.9.0", listed.url()),
        () -> assertEquals(2, listed.highlights().size()),
        () -> assertNull(elsewhere.installer(), "an installer at another address is left to the download page"),
        () -> assertNull(withoutDigest.installer(), "nothing to compare the download with: left to the download page"),
        () -> assertEquals(UpdateService.DOWNLOAD_PAGE, otherPage.url(), "a release page outside the project is not linked to"),
        () -> assertThrows(IOException.class, () -> updater.release(nameless, true, null)));
  }

  // ----------------------------------------------------------------- check

  @Test
  void aNewerReleaseIsAvailableAndTheSameOrAnOlderOneIsNot() throws IOException {
    publish("3.9.0", 2000);

    Map<String, Object> older = updater("3.8.0").check(false);
    Map<String, Object> same = updater("3.9.0").check(false);
    Map<String, Object> newer = updater("3.10.0").check(false);

    Map<String, Object> found = part(older, "release");
    assertAll(
        () -> assertEquals("available", older.get("state")),
        () -> assertEquals("3.8.0", older.get("currentVersion")),
        () -> assertEquals("3.9.0", found.get("version")),
        () -> assertEquals("TrackHounds 3.9.0", found.get("name")),
        () -> assertEquals(true, found.get("installer")),
        () -> assertEquals(2000L, found.get("size")),
        () -> assertEquals(List.of("An updater. TrackHounds looks for a new version when it starts and installs it on a click.",
            "The notice can be put away with Later, see the guide."), found.get("highlights")),
        () -> assertNull(older.get("problem")),
        () -> assertNotNull(older.get("checkedAt")),
        () -> assertEquals("current", same.get("state")),
        () -> assertEquals("3.9.0", part(same, "release").get("version"), "the page says which release is the latest"),
        () -> assertEquals("current", newer.get("state"), "a copy ahead of the latest release is not offered an older one"));
  }

  @Test
  void theLookAtStartIsMadeOnceAndStaysSilent() throws IOException {
    UpdateService updater = updater("3.8.0");

    Map<String, Object> unanswered = updater.check(true);
    publish("3.9.0", 2000);
    Map<String, Object> again = updater.check(true);
    Map<String, Object> clicked = updater.check(false);

    UpdateService answered = updater("3.8.0");
    Map<String, Object> atStart = answered.check(true);

    assertAll(
        () -> assertEquals("idle", unanswered.get("state"), "nobody answered: nothing is shown"),
        () -> assertNull(unanswered.get("problem"), "and nothing is said about it"),
        () -> assertEquals("idle", again.get("state"), "the look at start-up is made once in the life of the program"),
        () -> assertEquals("available", clicked.get("state"), "a click on Check for updates asks whenever it is clicked"),
        () -> assertEquals("available", atStart.get("state")),
        () -> assertEquals(false, atStart.get("later")));
  }

  @Test
  void switchedOffNothingIsAskedAtStart() throws IOException {
    publish("3.9.0", 2000);
    Path settings = properties.getDataDir().resolve(UpdateService.SETTINGS_FILE);
    Files.writeString(settings, "{\"somethingElse\": 7}");
    UpdateService updater = updater("3.8.0");
    boolean usual = updater.checkAtStart();

    Map<String, Object> saved = updater.setCheckAtStart(false);
    Map<String, Object> atStart = updater.check(true);
    Map<String, Object> clicked = updater.check(false);
    JsonNode file = mapper.readTree(Files.readString(settings));
    boolean anotherStart = updater("3.8.0").checkAtStart();

    Map<String, Object> on = updater.setCheckAtStart(true);
    Files.writeString(settings, "not json at all");
    boolean unreadable = updater("3.8.0").checkAtStart();

    assertAll(
        () -> assertTrue(usual, "on unless it was switched off"),
        () -> assertEquals(false, saved.get("checkAtStart")),
        () -> assertEquals("idle", atStart.get("state"), "switched off: GitHub is not asked at start-up"),
        () -> assertEquals("available", clicked.get("state"), "the button still asks"),
        () -> assertFalse(file.get(UpdateService.CHECK_AT_START).asBoolean()),
        () -> assertEquals(7, file.get("somethingElse").asInt(), "whatever else the settings file holds is kept"),
        () -> assertFalse(anotherStart, "it stays off through a restart"),
        () -> assertEquals(true, on.get("checkAtStart")),
        () -> assertTrue(unreadable, "a file that cannot be read means the usual setting"));
  }

  @Test
  void aClickSaysWhatWentWrong() throws IOException {
    UpdateService nobody = updater("3.8.0");
    Map<String, Object> unanswered = nobody.check(false);

    serve(exchange -> respond(exchange, 403, "{\"message\":\"rate limit\"}".getBytes(StandardCharsets.UTF_8)));
    Map<String, Object> refused = updater("3.8.0").check(false);

    properties.getUpdate().setFeed(feed.toString());
    publish("3.9.0", 2000);
    Map<String, Object> afterwards = nobody.check(false);
    Map<String, Object> noVersion = updater("development").check(false);

    assertAll(
        () -> assertEquals("idle", unanswered.get("state")),
        () -> assertEquals("check", part(unanswered, "problem").get("stage")),
        () -> assertEquals("GitHub could not be reached. Check the internet connection and try again.", part(unanswered, "problem").get("message")),
        () -> assertEquals("GitHub answered 403. Try again in a while.", part(refused, "problem").get("message")),
        () -> assertEquals("idle", noVersion.get("state")),
        () -> assertTrue(String.valueOf(part(noVersion, "problem").get("message")).startsWith("The latest release is 3.9.0"),
            "a copy whose version cannot be read as one says which release is the latest and that it cannot compare"),
        () -> assertEquals("available", afterwards.get("state")),
        () -> assertNull(afterwards.get("problem"), "the next answer takes the message away"));
  }

  // -------------------------------------------------------------- download

  @Test
  void theInstallerIsFetchedAndComparedWithWhatIsListed() throws Exception {
    byte[] bytes = publish("3.9.0", 300_000);
    UpdateService updater = updater("3.8.0");
    Path folder = updater.updatesDir();
    Files.createDirectories(folder);
    Files.writeString(folder.resolve("TrackHounds-3.7.0.exe"), "an installer of an earlier update");
    Files.writeString(folder.resolve("TrackHounds-3.7.0.exe.part"), "begun and never finished");
    updater.check(false);

    updater.startDownload();
    Map<String, Object> done = afterDownload(updater);
    Map<String, Object> askedAgain = updater("3.8.0").check(false);

    assertAll(
        () -> assertEquals("ready", done.get("state")),
        () -> assertNull(done.get("problem")),
        () -> assertArrayEquals(bytes, Files.readAllBytes(folder.resolve("TrackHounds-3.9.0.exe"))),
        () -> assertFalse(Files.exists(folder.resolve("TrackHounds-3.9.0.exe.part"))),
        () -> assertFalse(Files.exists(folder.resolve("TrackHounds-3.7.0.exe")), "the installer of an earlier update is cleared away"),
        () -> assertFalse(Files.exists(folder.resolve("TrackHounds-3.7.0.exe.part"))),
        () -> assertEquals("ready", askedAgain.get("state"), "after a restart the file that is here is found whole and not fetched again"));
  }

  @Test
  void aFileThatIsNotTheOneListedIsDeleted() throws Exception {
    byte[] bytes = installerBytes(50_000);
    Files.write(feed.resolve("TrackHounds-3.9.0.exe"), bytes);
    Files.writeString(feed.resolve("latest.json"), mapper.writeValueAsString(release("3.9.0", bytes.length, "12".repeat(32), "TrackHounds-3.9.0.exe")));
    UpdateService updater = updater("3.8.0");
    updater.check(false);

    updater.startDownload();
    Map<String, Object> done = afterDownload(updater);
    TrackHoundsAPIException install = assertThrows(TrackHoundsAPIException.class, updater::install);

    assertAll(
        () -> assertEquals("available", done.get("state")),
        () -> assertEquals("download", part(done, "problem").get("stage")),
        () -> assertTrue(String.valueOf(part(done, "problem").get("message")).startsWith("The file that arrived is not the one GitHub lists")),
        () -> assertFalse(Files.exists(updater.updatesDir().resolve("TrackHounds-3.9.0.exe")), "nothing is kept that could be run"),
        () -> assertFalse(Files.exists(updater.updatesDir().resolve("TrackHounds-3.9.0.exe.part"))),
        () -> assertEquals(HttpStatus.CONFLICT, install.getStatus()),
        () -> assertTrue(started.isEmpty(), "and nothing is started"));
  }

  @Test
  void aDownloadThatBreaksOffGoesOnFromWhereItStopped() throws Exception {
    byte[] bytes = installerBytes(400_000);
    String digest = sha256(bytes);
    List<String> ranges = new CopyOnWriteArrayList<>();
    int[] breakAfter = { 150_000 };
    String address = serve(exchange -> {
      if (exchange.getRequestURI().getPath().endsWith("/latest")) {
        respond(exchange, 200, mapper.writeValueAsBytes(release("3.9.0", bytes.length, digest, "http://127.0.0.1:" + server.getAddress().getPort() + "/files/TrackHounds-3.9.0.exe")));
        return;
      }
      String range = exchange.getRequestHeaders().getFirst("Range");
      ranges.add(String.valueOf(range));
      int from = range == null ? 0 : Integer.parseInt(range.replace("bytes=", "").replace("-", ""));
      exchange.getResponseHeaders().add("Content-Range", "bytes " + from + "-" + (bytes.length - 1) + "/" + bytes.length);
      exchange.sendResponseHeaders(range == null ? 200 : 206, bytes.length - from);
      try (OutputStream out = exchange.getResponseBody()) {
        int until = breakAfter[0] > 0 ? Math.min(bytes.length, from + breakAfter[0]) : bytes.length;
        out.write(bytes, from, until - from);
        out.flush();
        if (until < bytes.length) {
          // The line drops: fewer bytes than were promised.
          exchange.close();
        }
      }
    });
    properties.getUpdate().setFeed(address + "/latest");
    UpdateService updater = updater("3.8.0");
    updater.check(false);
    Path part = updater.updatesDir().resolve("TrackHounds-3.9.0.exe.part");

    updater.startDownload();
    Map<String, Object> broken = afterDownload(updater);
    long kept = Files.exists(part) ? Files.size(part) : -1;
    breakAfter[0] = 0;
    updater.startDownload();
    Map<String, Object> done = afterDownload(updater);

    assertAll(
        () -> assertEquals("available", broken.get("state")),
        () -> assertEquals("download", part(broken, "problem").get("stage")),
        () -> assertTrue(String.valueOf(part(broken, "problem").get("message")).contains("it goes on from where it stopped")),
        () -> assertTrue(kept > 0 && kept < bytes.length, "what arrived is kept: " + kept),
        () -> assertEquals(List.of("null", "bytes=" + kept + "-"), ranges, "the second request asks for the rest only"),
        () -> assertEquals("ready", done.get("state")),
        () -> assertNull(done.get("problem")),
        () -> assertArrayEquals(bytes, Files.readAllBytes(updater.updatesDir().resolve("TrackHounds-3.9.0.exe")), "the two halves make the file that is listed"));
  }

  @Test
  void aDownloadCanBeStoppedAndOneThatStandsStillIsGivenUp() throws Exception {
    byte[] bytes = installerBytes(200_000);
    String digest = sha256(bytes);
    CountDownLatch release = new CountDownLatch(1);
    String address = serve(exchange -> {
      if (exchange.getRequestURI().getPath().endsWith("/latest")) {
        respond(exchange, 200, mapper.writeValueAsBytes(release("3.9.0", bytes.length, digest, "http://127.0.0.1:" + server.getAddress().getPort() + "/files/TrackHounds-3.9.0.exe")));
        return;
      }
      exchange.sendResponseHeaders(200, bytes.length);
      OutputStream out = exchange.getResponseBody();
      out.write(bytes, 0, 70_000);
      out.flush();
      try {
        // The rest never comes while the test looks on.
        release.await(20, TimeUnit.SECONDS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
      exchange.close();
    });
    properties.getUpdate().setFeed(address + "/latest");
    try {
      UpdateService stopped = updater("3.8.0");
      stopped.check(false);
      stopped.startDownload();
      Map<String, Object> under = waitForBytes(stopped);
      stopped.cancelDownload();
      Map<String, Object> afterStop = afterDownload(stopped);

      UpdateService still = updater("3.8.0");
      still.stallAfter = Duration.ofMillis(500);
      still.check(false);
      still.startDownload();
      waitForBytes(still);
      Map<String, Object> givenUp = afterDownload(still);

      assertAll(
          () -> assertEquals("downloading", under.get("state")),
          () -> assertEquals(200_000L, part(under, "download").get("total")),
          () -> assertTrue((Long) part(under, "download").get("received") > 0),
          () -> assertEquals("available", afterStop.get("state")),
          () -> assertNull(afterStop.get("problem"), "stopped on purpose: nothing went wrong"),
          () -> assertEquals("available", givenUp.get("state"), "a download that stands still does not hang for ever"),
          () -> assertEquals("download", part(givenUp, "problem").get("stage")));
    } finally {
      release.countDown();
    }
  }

  private static Map<String, Object> waitForBytes(UpdateService updater) throws InterruptedException {
    for (int i = 0; i < 400; i++) {
      Map<String, Object> status = updater.status();
      Map<String, Object> download = part(status, "download");
      if (download == null || (Long) download.get("received") > 0) {
        return status;
      }
      Thread.sleep(25);
    }
    return updater.status();
  }

  @Test
  void aCopyTheInstallerDidNotPutThereIsSentToTheDownloadPage() throws IOException {
    publish("3.9.0", 2000);
    properties.getUpdate().setAssumeInstalledAt(null);
    UpdateService updater = updater("3.8.0");

    Map<String, Object> found = updater.check(false);
    TrackHoundsAPIException download = assertThrows(TrackHoundsAPIException.class, updater::startDownload);

    assertAll(
        () -> assertEquals("available", found.get("state"), "the notice is shown all the same"),
        () -> assertEquals(false, found.get("canInstall")),
        () -> assertEquals("development", found.get("whyNot"), "the tests run from the classes, not from an installed copy"),
        () -> assertNull(found.get("installMode")),
        () -> assertEquals(UpdateService.DOWNLOAD_PAGE, found.get("downloadPage")),
        () -> assertEquals(HttpStatus.CONFLICT, download.getStatus()),
        () -> assertEquals("available", state(updater)));
  }

  // --------------------------------------------------------------- install

  @Test
  void installWritesABackupStartsTheHelperAndCloses() throws Exception {
    publish("3.9.0", 60_000);
    UpdateService updater = updater("3.8.0");
    TrackHoundsAPIException tooEarly = assertThrows(TrackHoundsAPIException.class, updater::install);
    updater.check(false);
    updater.startDownload();
    afterDownload(updater);
    Path folder = updater.updatesDir();
    Files.writeString(folder.resolve(UpdateService.RESULT_FILE), "1603");
    Files.writeString(folder.resolve(UpdateService.HELPER_LOG), "the log of an earlier try");

    Map<String, Object> installing = updater.install();
    for (int i = 0; i < 200 && closed.isEmpty(); i++) {
      Thread.sleep(10);
    }
    JsonNode note = mapper.readTree(Files.readString(folder.resolve(UpdateService.PENDING_FILE)));
    Path helperFile = UpdateService.helperFile();
    String helper = Files.readString(helperFile);
    Path temporary = Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath().normalize();
    Path usual = InstalledCopy.usualFolder(Path.of("TrackHounds.exe"), System.getenv("LOCALAPPDATA"));
    List<String> backups;
    try (Stream<Path> files = Files.list(dataService.backupsDir())) {
      backups = files.map(path -> path.getFileName().toString()).filter(name -> name.contains("before-update")).toList();
    }
    TrackHoundsAPIException twice = assertThrows(TrackHoundsAPIException.class, updater::install);
    // The folder of the tests is named to the installer unless its path has a space, as the folder of a build may.
    Path copy = installed.toAbsolutePath().normalize();
    boolean spaces = copy.toString().chars().anyMatch(Character::isWhitespace);

    assertAll(
        () -> assertEquals(HttpStatus.CONFLICT, tooEarly.getStatus(), "nothing is installed that was not downloaded"),
        () -> assertEquals("installing", installing.get("state")),
        () -> assertEquals(1, backups.size(), "a backup is written first: " + backups),
        () -> assertTrue(backups.get(0).startsWith("trackhounds-before-update-to-3-9-0-"), backups.toString()),
        () -> assertEquals("3.8.0", note.get("from").asText()),
        () -> assertEquals("3.9.0", note.get("to").asText()),
        () -> assertFalse(Files.exists(folder.resolve(UpdateService.RESULT_FILE)), "the result of an earlier try is not left to be read as this one's"),
        () -> assertEquals(1, started.size()),
        () -> assertFalse(Files.exists(folder.resolve(UpdateService.HELPER_LOG)), "nor the log of an earlier try"),
        () -> assertEquals(List.of(helperFile.toString(), String.valueOf(ProcessHandle.current().pid()),
            folder.resolve("TrackHounds-3.9.0.exe").toString(), spaces ? "PAGES" : "NAMED_FOLDER", spaces ? "-" : copy.toString(),
            copy.resolve("TrackHounds.exe").toString(), folder.resolve(UpdateService.RESULT_FILE).toString(), folder.resolve(UpdateService.HELPER_LOG).toString(),
            usual == null ? "-" : usual.resolve("TrackHounds.exe").toString()), started.get(0)),
        () -> assertEquals(temporary, helperFile.getParent(), "the helper is not written into the data folder: the installer may be clearing a folder around it"),
        () -> assertEquals(List.of(temporary), startedIn, "and it does not work in the data folder either"),
        () -> assertFalse(Files.exists(folder.resolve(UpdateService.HELPER_FILE))),
        () -> assertEquals(UpdateService.HELPER_SCRIPT, helper),
        () -> assertFalse(helper.replace("\r\n", "").contains("\n"), "every line of the batch file ends in CR LF"),
        () -> assertEquals(List.of("3.9.0"), closed, "the program closes once the helper is started"),
        () -> assertEquals(HttpStatus.CONFLICT, twice.getStatus(), "a second click while it closes starts nothing more"),
        () -> assertEquals(1, started.size()));
  }

  @Test
  void theInstallerIsRunAsTheFolderAllows() {
    Path local = Path.of("home", "AppData", "Local").toAbsolutePath();
    Path usual = InstalledCopy.usualFolder(Path.of("anywhere", "TrackHounds.exe"), local.toString());
    Path data = local.resolve("TrackHounds");
    Path other = Path.of("programs", "TrackHounds").toAbsolutePath();
    Path spaced = Path.of("my programs", "TrackHounds").toAbsolutePath();
    Path helper = Path.of("temp", "install-update.cmd");
    Path installer = Path.of("updates", "TrackHounds-3.9.2.exe");
    Path result = Path.of("updates", "update-result.txt");
    Path log = Path.of("updates", "install-update.log");
    boolean spacesInThePath = other.toString().chars().anyMatch(Character::isWhitespace);
    InstalledCopy.Mode named = spacesInThePath ? InstalledCopy.Mode.PAGES : InstalledCopy.Mode.NAMED_FOLDER;

    assertAll(
        () -> assertEquals(local.resolve("TrackHoundsProgram"), usual, "where the installer puts the program by itself: a folder of its own beside the data"),
        () -> assertNull(InstalledCopy.usualFolder(Path.of("TrackHounds.exe"), null)),
        () -> assertEquals(InstalledCopy.Mode.USUAL_FOLDER, InstalledCopy.mode(usual, usual, data), "in its usual folder no folder is named"),
        () -> assertEquals(InstalledCopy.Mode.USUAL_FOLDER, InstalledCopy.mode(Path.of(usual + "\\"), usual, data), "a trailing separator is the same folder"),
        () -> assertEquals(InstalledCopy.Mode.USUAL_FOLDER, InstalledCopy.mode(data, usual, data),
            "a program in the data folder itself, as up to 3.9.1: no folder is named, so the installer takes it out of there"),
        () -> assertEquals(InstalledCopy.Mode.USUAL_FOLDER, InstalledCopy.mode(other, usual, other.resolve("data")), "the same for a data folder further inside the program's"),
        () -> assertEquals(named, InstalledCopy.mode(other, usual, data), "a folder of the user's own, the data elsewhere: the folder is named"),
        () -> assertEquals(named, InstalledCopy.mode(other, usual, Path.of(other + "Data")), "a data folder whose name only begins like the program's is not inside it"),
        () -> assertEquals(named, InstalledCopy.mode(other, usual, null)),
        () -> assertEquals(InstalledCopy.Mode.PAGES, InstalledCopy.mode(spaced, usual, data), "a space cannot go on the installer's command line: its pages are shown"),
        () -> assertEquals(InstalledCopy.Mode.PAGES, InstalledCopy.mode(spaced, null, null)),
        () -> assertTrue(InstalledCopy.inside(data.resolve("backups"), data)),
        () -> assertTrue(InstalledCopy.inside(data, data)),
        () -> assertFalse(InstalledCopy.inside(data, data.resolve("app"))),
        () -> assertEquals(List.of(helper.toString(), "41", installer.toString(), "USUAL_FOLDER", "-", data.resolve("TrackHounds.exe").toString(), result.toString(), log.toString(),
            usual.resolve("TrackHounds.exe").toString()),
            UpdateService.helperCommand(helper, 41, installer,
                new InstalledCopy.Location(data.resolve("TrackHounds.exe"), data, InstalledCopy.Mode.USUAL_FOLDER, usual.resolve("TrackHounds.exe")), result, log),
            "the helper is told where the program will be if the installer moves it"),
        () -> assertEquals(List.of("-", "-"), List.of(
            UpdateService.helperCommand(helper, 41, installer, new InstalledCopy.Location(spaced.resolve("TrackHounds.exe"), spaced, InstalledCopy.Mode.PAGES, null), result, log).get(4),
            UpdateService.helperCommand(helper, 41, installer, new InstalledCopy.Location(spaced.resolve("TrackHounds.exe"), spaced, InstalledCopy.Mode.PAGES, null), result, log).get(8))),
        () -> assertEquals(other.toString(),
            UpdateService.helperCommand(helper, 41, installer, new InstalledCopy.Location(other.resolve("TrackHounds.exe"), other, InstalledCopy.Mode.NAMED_FOLDER, null), result, log).get(4)));
  }

  @Test
  void anInstalledCopyIsKnownByItsLauncherAndByWindows() {
    Path launcher = Path.of("programs", "TrackHounds", "TrackHounds.exe").toAbsolutePath().normalize();
    // Compared with what Windows answers letter by letter, which holds for a path in plain letters.
    Path folder = Path.of("programs", "TrackHounds");

    assertAll(
        () -> assertEquals(Optional.of(launcher), InstalledCopy.launcher("Windows 11", "jpackage", launcher.toString())),
        () -> assertEquals(Optional.empty(), InstalledCopy.launcher("Windows 11", null, launcher.toString()), "a jar started by hand"),
        () -> assertEquals(Optional.empty(), InstalledCopy.launcher("Linux", "jpackage", launcher.toString())),
        () -> assertEquals(Optional.empty(), InstalledCopy.launcher("Windows 11", "jpackage", launcher.resolveSibling("java.exe").toString())),
        () -> assertEquals(Optional.of("C:\\Users\\someone\\AppData\\Local\\TrackHounds\\"),
            InstalledCopy.installLocation("    InstallLocation    REG_SZ    C:\\Users\\someone\\AppData\\Local\\TrackHounds\\")),
        () -> assertEquals(Optional.empty(), InstalledCopy.installLocation("    DisplayName    REG_SZ    TrackHounds")),
        () -> assertEquals(Optional.empty(), InstalledCopy.installLocation("End of search: 2 match(es) found.")),
        () -> assertTrue(InstalledCopy.isRegistered(folder, List.of(folder + "\\"))),
        () -> assertTrue(InstalledCopy.isRegistered(folder, List.of(folder.toString().toUpperCase()))),
        () -> assertFalse(InstalledCopy.isRegistered(folder, List.of(folder + "Trial\\")), "a folder that only begins the same is another program"),
        () -> assertFalse(InstalledCopy.isRegistered(folder, List.of()), "nothing registered: a portable copy"));
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void theHelperWaitsForTheProgramRunsTheInstallerAndWritesItsCode() throws Exception {
    // A folder with a space in its name, as a user's own folder often has one.
    Path folder = properties.getDataDir().toAbsolutePath().resolve(UpdateService.FOLDER).resolve("with space");
    Files.createDirectories(folder);
    Path helper = folder.resolve(UpdateService.HELPER_FILE);
    Path result = folder.resolve(UpdateService.RESULT_FILE);
    Path log = folder.resolve(UpdateService.HELPER_LOG);
    Files.writeString(helper, UpdateService.HELPER_SCRIPT, StandardCharsets.US_ASCII);
    Path system = Path.of(System.getenv("SystemRoot"), "System32");
    // "where.exe" stands in for the installer: handed "/passive" it ends at once with code 2.
    Path installer = system.resolve("where.exe");
    // The program to wait for: something that runs for about three seconds.
    Process program = new ProcessBuilder(system.resolve("ping.exe").toString(), "-n", "4", "127.0.0.1").redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    // Neither the program nor a program in the usual folder is there afterwards.
    InstalledCopy.Location copy = new InstalledCopy.Location(folder.resolve("TrackHounds.exe"), folder, InstalledCopy.Mode.USUAL_FOLDER, folder.resolve("usual").resolve("TrackHounds.exe"));

    Process running = new ProcessBuilder(UpdateService.helperCommand(helper, program.pid(), installer, copy, result, log))
        .directory(system.toFile()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    running.getOutputStream().close();
    boolean wroteBeforeTheProgramEnded = false;
    boolean logCouldBeMoved = false;
    while (program.isAlive()) {
      wroteBeforeTheProgramEnded |= Files.exists(result);
      if (!logCouldBeMoved && Files.exists(log)) {
        // The helper keeps its log closed between two lines: it can be moved away while the helper waits.
        try {
          Files.move(log, log.resolveSibling("moved.log"));
          logCouldBeMoved = true;
        } catch (IOException e) {
          // Caught in the moment of a write: the next round tries again.
        }
      }
      Thread.sleep(50);
    }
    boolean ended = running.waitFor(30, TimeUnit.SECONDS);
    String before = Files.exists(log.resolveSibling("moved.log")) ? Files.readString(log.resolveSibling("moved.log")) : "";
    String output = Files.exists(log) ? Files.readString(log) : "";
    String code = Files.exists(result) ? Files.readString(result).trim() : "no result file";
    boolean early = wroteBeforeTheProgramEnded;
    boolean moved = logCouldBeMoved;

    // The program was moved by the installer: it is in the usual folder now, and that is the one started.
    Files.deleteIfExists(log);
    Files.deleteIfExists(result);
    // (The process to wait for is the one that has just ended.)
    Process again = new ProcessBuilder(UpdateService.helperCommand(helper, program.pid(), installer,
        new InstalledCopy.Location(folder.resolve("TrackHounds.exe"), folder, InstalledCopy.Mode.USUAL_FOLDER, installer), result, log))
        .directory(system.toFile()).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
    again.getOutputStream().close();
    boolean endedAgain = again.waitFor(30, TimeUnit.SECONDS);
    String second = Files.exists(log) ? Files.readString(log) : "";

    assertAll(
        () -> assertTrue(ended, "the helper ends by itself"),
        () -> assertFalse(early, "the installer is not started while the program runs"),
        () -> assertTrue(moved, "the helper holds no file open while it waits"),
        () -> assertTrue(before.contains("Waiting for TrackHounds, process " + program.pid() + ", to close."), before),
        () -> assertEquals("2", code, "the code the installer ended with: " + output),
        () -> assertTrue(output.contains("TrackHounds has closed after"), output),
        () -> assertTrue(output.contains("The installer ended with code 2."), output),
        () -> assertTrue(output.contains("The program was not found afterwards, so it was not started again."), output),
        () -> assertTrue(endedAgain),
        () -> assertTrue(second.contains("The program is in its usual folder now: \"" + installer + "\""), second),
        () -> assertEquals("The installer ended with code 2.", UpdateService.whyNotInstalled("2")));
  }

  // --------------------------------------------------------------- outcome

  @Test
  void theNextStartSaysWhatCameOfTheUpdate() throws IOException {
    Path folder = properties.getDataDir().resolve(UpdateService.FOLDER);
    Files.createDirectories(folder);
    Path pending = folder.resolve(UpdateService.PENDING_FILE);
    Path result = folder.resolve(UpdateService.RESULT_FILE);
    Path installer = folder.resolve("TrackHounds-3.9.0.exe");
    String note = "{\"from\":\"3.8.0\",\"to\":\"3.9.0\",\"at\":\"2026-12-26T12:00:00Z\"}";

    Files.writeString(pending, note);
    Files.writeString(result, "0\r\n");
    Files.writeString(installer, "the installer that was run");
    UpdateService updated = updater("3.9.0");
    Map<String, Object> worked = part(updated.status(), "result");
    boolean installerGone = !Files.exists(installer);
    boolean notesGone = !Files.exists(pending) && !Files.exists(result);
    Object afterReading = updated.acknowledge().get("result");
    Object anotherStart = updater("3.9.0").status().get("result");

    Files.writeString(pending, note);
    Files.writeString(result, "1602");
    Files.writeString(installer, "the installer that was run");
    Map<String, Object> cancelled = part(updater("3.8.0").status(), "result");
    boolean installerKept = Files.exists(installer);

    Files.writeString(pending, note);
    Files.writeString(result, UpdateService.NOT_CLOSED);
    Map<String, Object> notClosed = part(updater("3.8.0").status(), "result");

    Files.writeString(pending, note);
    Files.deleteIfExists(result);
    Map<String, Object> unfinished = part(updater("3.8.0").status(), "result");

    Files.writeString(pending, note);
    Files.writeString(result, "0");
    Map<String, Object> unchanged = part(updater("3.8.0").status(), "result");

    assertAll(
        () -> assertEquals("updated", worked.get("outcome")),
        () -> assertEquals("3.9.0", worked.get("version")),
        () -> assertEquals("3.8.0", worked.get("from")),
        () -> assertTrue(installerGone, "the installer has done its work and is removed"),
        () -> assertTrue(notesGone),
        () -> assertNull(afterReading, "read once, the note is gone"),
        () -> assertNull(anotherStart, "and the start after that says nothing"),
        () -> assertEquals("failed", cancelled.get("outcome")),
        () -> assertEquals("1602", cancelled.get("code")),
        () -> assertEquals("The installation was cancelled.", cancelled.get("message")),
        () -> assertTrue(installerKept, "kept, so trying again does not fetch it again"),
        () -> assertEquals("TrackHounds did not close in time, so the installer was not started.", notClosed.get("message")),
        () -> assertEquals("The installer did not finish.", unfinished.get("message")),
        () -> assertNull(unfinished.get("code")),
        () -> assertEquals("The installer finished, but this is still the version from before.", unchanged.get("message")));
  }

  // ------------------------------------------------------------- the pages

  @Test
  void theUpdaterAsThePagesUseIt() throws Exception {
    publish("3.9.0", 40_000);
    properties.getUpdate().setCurrentVersion("3.8.0");

    mvc.perform(get("/app/update"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.currentVersion").value("3.8.0"))
        .andExpect(jsonPath("$.checkAtStart").value(true))
        .andExpect(jsonPath("$.downloadPage").value(UpdateService.DOWNLOAD_PAGE))
        .andExpect(jsonPath("$.later").value(false));
    mvc.perform(put("/app/update/settings").contentType(MediaType.APPLICATION_JSON).content("{\"checkAtStart\":false}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.checkAtStart").value(false));
    mvc.perform(put("/app/update/settings").contentType(MediaType.APPLICATION_JSON).content("{\"checkAtStart\":\"no\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.checkAtStart").exists());
    mvc.perform(put("/app/update/settings").contentType(MediaType.APPLICATION_JSON).content("{\"checkAtStart\":true}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.checkAtStart").value(true));
    mvc.perform(post("/app/update/check"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.state").value("available"))
        .andExpect(jsonPath("$.release.version").value("3.9.0"))
        .andExpect(jsonPath("$.release.size").value(40_000))
        .andExpect(jsonPath("$.release.highlights.length()").value(2))
        .andExpect(jsonPath("$.release.url").value("https://github.com/hctynch/trackhounds/releases/tag/v3.9.0"));
    mvc.perform(post("/app/update/later"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.later").value(true))
        .andExpect(jsonPath("$.state").value("available"));
    mvc.perform(post("/app/update/install"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message").value("The new version is not downloaded yet."));
    mvc.perform(post("/app/update/cancel")).andExpect(status().isOk());
    mvc.perform(post("/app/update/acknowledge"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.result").doesNotExist());
  }

  // ---------------------------------------------------------- a small server

  @FunctionalInterface
  private interface Handler {
    void handle(HttpExchange exchange) throws IOException;
  }

  /** Start a server on this computer and make it the place the latest release is asked for. */
  private String serve(Handler handler) throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(runnable -> {
      Thread thread = new Thread(runnable, "update-test-server");
      thread.setDaemon(true);
      return thread;
    }));
    List<Throwable> failures = new ArrayList<>();
    server.createContext("/", exchange -> {
      try {
        handler.handle(exchange);
      } catch (IOException | RuntimeException e) {
        failures.add(e);
      } finally {
        exchange.close();
      }
    });
    server.start();
    String address = "http://127.0.0.1:" + server.getAddress().getPort();
    properties.getUpdate().setFeed(address);
    return address;
  }

  private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, body.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(body);
    }
  }
}
