package com.trackhounds.trackhounds.Controller;

import java.io.IOException;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Service.UpdateService;

/**
 * The updater as the pages use it; see {@link UpdateService}. Every call
 * answers with where the updater stands, so a page needs no second request.
 * None of them touches the database, but for the backup before an install.
 */
@RestController
@CrossOrigin("*")
@RequestMapping("/app/update")
public class UpdateController {

  private final UpdateService updates;

  public UpdateController(UpdateService updates) {
    this.updates = updates;
  }

  /** Where the updater stands. Asks nobody. */
  @GetMapping
  public Map<String, Object> status() {
    return updates.status();
  }

  /**
   * Ask GitHub for the latest release.
   *
   * @param atStart true for the look a page asks for once TrackHounds is up:
   *                made once, not at all when it is switched off, and silent
   *                without an answer
   */
  @PostMapping("/check")
  public Map<String, Object> check(@RequestParam(value = "atStart", defaultValue = "false") boolean atStart) {
    return updates.check(atStart);
  }

  /** Start fetching the installer of the release that was found. */
  @PostMapping("/download")
  public Map<String, Object> download() {
    return updates.startDownload();
  }

  /** Stop the download; what has arrived is kept. */
  @PostMapping("/cancel")
  public Map<String, Object> cancel() {
    return updates.cancelDownload();
  }

  /** Write a backup, start the installer's helper and close TrackHounds. */
  @PostMapping("/install")
  public Map<String, Object> install() {
    return updates.install();
  }

  /** Put the notice away until TrackHounds is started again. */
  @PostMapping("/later")
  public Map<String, Object> later() {
    return updates.later();
  }

  /** The note about the last update has been read. */
  @PostMapping("/acknowledge")
  public Map<String, Object> acknowledge() {
    return updates.acknowledge();
  }

  /**
   * Switch the look for a new version at start-up on or off.
   *
   * @param settings {@code checkAtStart}, true or false
   */
  @PutMapping("/settings")
  public Map<String, Object> settings(@RequestBody(required = false) Map<String, Object> settings) throws IOException {
    Object value = settings == null ? null : settings.get("checkAtStart");
    if (!(value instanceof Boolean on)) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "The setting cannot be saved.", Map.of("checkAtStart", "Send true or false."));
    }
    return updates.setCheckAtStart(on);
  }
}
