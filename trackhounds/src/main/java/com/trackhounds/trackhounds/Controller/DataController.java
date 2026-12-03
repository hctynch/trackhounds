package com.trackhounds.trackhounds.Controller;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;
import com.trackhounds.trackhounds.Service.DataService;

/**
 * Backups, restores and past hunts; see {@link DataService}.
 */
@RestController
@CrossOrigin("*")
@RequestMapping("/data")
public class DataController {

  private final DataService dataService;

  public DataController(DataService dataService) {
    this.dataService = dataService;
  }

  @GetMapping
  public Map<String, Object> status() throws IOException {
    return dataService.status();
  }

  @GetMapping("/backups")
  public List<Map<String, Object>> backups() throws IOException {
    return dataService.listBackups();
  }

  /**
   * Save a backup.
   *
   * @param label optional words for the file name, saying what the copy was
   *              taken before ("before stake change")
   */
  @PostMapping("/backups")
  public Map<String, Object> backup(@RequestParam(value = "label", required = false) String label) throws IOException, SQLException {
    return dataService.backup(label);
  }

  /** A fresh copy of the database as a download. */
  @GetMapping("/backups/download")
  public ResponseEntity<Resource> download() throws IOException, SQLException {
    Path snapshot = dataService.snapshotForDownload();
    // The temp file disappears once the response has been streamed.
    InputStream stream = Files.newInputStream(snapshot, StandardOpenOption.READ, StandardOpenOption.DELETE_ON_CLOSE);
    return ResponseEntity.ok()
        // The name holds the hunt's title: encoded so that any title arrives whole.
        .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(dataService.downloadName(), StandardCharsets.UTF_8).build().toString())
        .contentType(MediaType.APPLICATION_OCTET_STREAM)
        .contentLength(Files.size(snapshot))
        .body(new InputStreamResource(stream));
  }

  @PostMapping("/backups/{file}/restore")
  public Map<String, Object> restoreBackup(@PathVariable("file") String file) throws IOException, SQLException {
    return dataService.restoreBackup(file);
  }

  @DeleteMapping("/backups/{file}")
  public void deleteBackup(@PathVariable("file") String file) throws IOException {
    dataService.deleteBackup(file);
  }

  @PostMapping("/restore")
  public Map<String, Object> restore(@RequestParam("file") MultipartFile file) throws IOException, SQLException {
    requireFile(file);
    try (InputStream in = file.getInputStream()) {
      return dataService.restoreUpload(in, file.getOriginalFilename());
    }
  }

  @GetMapping("/hunts")
  public List<Map<String, Object>> hunts() throws IOException {
    return dataService.listHunts();
  }

  @PostMapping("/hunts")
  public Map<String, Object> archive() throws IOException, SQLException {
    return dataService.archiveCurrentHunt();
  }

  @PostMapping("/hunts/import")
  public Map<String, Object> importHunt(@RequestParam("file") MultipartFile file) throws IOException, SQLException {
    requireFile(file);
    try (InputStream in = file.getInputStream()) {
      return dataService.importHunt(in, file.getOriginalFilename());
    }
  }

  @PostMapping("/hunts/{file}/open")
  public Map<String, Object> open(@PathVariable("file") String file) throws IOException, SQLException {
    return dataService.openHunt(file);
  }

  @DeleteMapping("/hunts/{file}")
  public void delete(@PathVariable("file") String file) throws IOException {
    dataService.deleteHunt(file);
  }

  /**
   * What the export and import dialogs show: the flash drives plugged in, the
   * hunt files found on them, the hunt that is open and the name an exported
   * file gets.
   */
  @GetMapping("/transfer")
  public Map<String, Object> transfer() {
    return dataService.transfer();
  }

  /**
   * Save the current hunt onto a flash drive.
   *
   * @param drive the drive's id from {@code GET /data/transfer}
   * @return the file that was written
   */
  @PostMapping("/transfer/export")
  public Map<String, Object> exportTo(@RequestParam("drive") String drive) throws IOException, SQLException {
    return dataService.exportTo(drive);
  }

  /** What an uploaded file holds, without doing anything with it. */
  @PostMapping("/transfer/inspect")
  public Map<String, Object> inspect(@RequestParam("file") MultipartFile file) throws IOException {
    requireFile(file);
    try (InputStream in = file.getInputStream()) {
      return dataService.inspect(in, file.getOriginalFilename());
    }
  }

  /**
   * Make a hunt file the current hunt: an uploaded file, or one found on a
   * flash drive ({@code path}, as listed by {@code GET /data/transfer}). The
   * hunt that is open is saved to past hunts first.
   */
  @PostMapping("/transfer/open")
  public Map<String, Object> openFile(@RequestParam(value = "file", required = false) MultipartFile file,
      @RequestParam(value = "path", required = false) String path) throws IOException, SQLException {
    if (path != null && !path.isBlank()) {
      return dataService.openFromDrive(path);
    }
    requireFile(file);
    try (InputStream in = file.getInputStream()) {
      return dataService.openUpload(in, file.getOriginalFilename());
    }
  }

  /** Add a hunt file found on a flash drive to past hunts without opening it. */
  @PostMapping("/transfer/keep")
  public Map<String, Object> keep(@RequestParam("path") String path) throws IOException, SQLException {
    return dataService.importFromDrive(path);
  }

  private static void requireFile(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new TrackHoundsAPIException(HttpStatus.BAD_REQUEST, "Choose a file first.", Map.of("file", "No file was uploaded."));
    }
  }
}
