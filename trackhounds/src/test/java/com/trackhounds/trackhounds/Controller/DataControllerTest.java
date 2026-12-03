package com.trackhounds.trackhounds.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.trackhounds.trackhounds.Config.TrackhoundsProperties;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;
import com.trackhounds.trackhounds.Service.DogService;
import com.trackhounds.trackhounds.Service.HuntService;

/**
 * Moving a hunt to another computer as the pages do it (the JSON names are
 * the contract): what is plugged in, export to a drive, a look at a chosen
 * file, and opening a file. Not transactional: backups and restores need the
 * single pooled connection for themselves.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DataControllerTest {

  @Autowired
  private MockMvc mvc;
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
    cleanUp();
  }

  @AfterEach
  void cleanUp() throws IOException {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    Path data = properties.getDataDir();
    for (Path folder : List.of(data.resolve("backups"), data.resolve("hunts"), drive.resolve("TrackHounds"), drive)) {
      if (Files.isDirectory(folder)) {
        try (Stream<Path> files = Files.list(folder)) {
          for (Path file : files.toList()) {
            if (Files.isRegularFile(file)) {
              Files.delete(file);
            }
          }
        }
      }
    }
    Files.deleteIfExists(drive.resolve("TrackHounds"));
    Files.deleteIfExists(drive);
  }

  private void hunt(String title, String... dogs) {
    huntRepository.save(new HuntEntity(title, "2026", StakeType.ALL_AGE, 5));
    for (String dog : dogs) {
      dogService.createDogs(List.of(new DogEntity(dog, "Dog " + dog, StakeType.ALL_AGE, "O", "S", "D")));
    }
  }

  @Test
  void aHuntGoesToADriveAndComesBackFromIt() throws Exception {
    hunt("Carried hunt", "1", "2");
    mvc.perform(get("/data/transfer"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.drives.length()").value(0))
        .andExpect(jsonPath("$.files.length()").value(0))
        .andExpect(jsonPath("$.current.title").value("Carried hunt"))
        .andExpect(jsonPath("$.current.dogs").value(2))
        .andExpect(jsonPath("$.exportName").isString());

    Files.createDirectories(drive);
    mvc.perform(get("/data/transfer"))
        .andExpect(jsonPath("$.drives.length()").value(1))
        .andExpect(jsonPath("$.drives[0].id").value(drive.toString()))
        .andExpect(jsonPath("$.drives[0].name").value("flash-drive"))
        .andExpect(jsonPath("$.drives[0].free").isNumber())
        .andExpect(jsonPath("$.drives[0].folder").value(drive.resolve("TrackHounds").toString()));

    mvc.perform(post("/data/transfer/export").param("drive", drive.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.file").isString())
        .andExpect(jsonPath("$.path").isString())
        .andExpect(jsonPath("$.drive").value("flash-drive"))
        .andExpect(jsonPath("$.hunt.title").value("Carried hunt"))
        .andExpect(jsonPath("$.hunt.dogs").value(2));
    mvc.perform(post("/data/transfer/export").param("drive", "Q:\\"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("That drive is no longer there."));

    Path exported;
    try (Stream<Path> files = Files.list(drive.resolve("TrackHounds"))) {
      exported = files.findFirst().orElseThrow();
    }
    byte[] bytes = Files.readAllBytes(exported);

    // The other computer has a hunt of its own open.
    dogService.clear();
    huntRepository.deleteAll();
    hunt("Open here", "9");

    mvc.perform(get("/data/transfer"))
        .andExpect(jsonPath("$.files.length()").value(1))
        .andExpect(jsonPath("$.files[0].path").value(exported.toString()))
        .andExpect(jsonPath("$.files[0].file").value(exported.getFileName().toString()))
        .andExpect(jsonPath("$.files[0].drive").value("flash-drive"))
        .andExpect(jsonPath("$.files[0].savedAt").isString())
        .andExpect(jsonPath("$.files[0].newer").value(false))
        .andExpect(jsonPath("$.files[0].hunt.title").value("Carried hunt"))
        .andExpect(jsonPath("$.current.title").value("Open here"));

    mvc.perform(multipart("/data/transfer/inspect").file(new MockMultipartFile("file", "carried.db", "application/octet-stream", bytes)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.file").value("carried.db"))
        .andExpect(jsonPath("$.readable").value(true))
        .andExpect(jsonPath("$.newer").value(false))
        .andExpect(jsonPath("$.hunt.title").value("Carried hunt"))
        .andExpect(jsonPath("$.hunt.dogs").value(2));
    mvc.perform(multipart("/data/transfer/inspect").file(new MockMultipartFile("file", "notes.db", "application/octet-stream", "hello".getBytes())))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("notes.db is not a TrackHounds database."));
    assertEquals("Open here", huntService.getHunt().getTitle());

    mvc.perform(post("/data/transfer/keep").param("path", exported.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hunt.title").value("Carried hunt"));
    assertEquals("Open here", huntService.getHunt().getTitle());

    mvc.perform(post("/data/transfer/open").param("path", exported.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hunt.title").value("Carried hunt"))
        .andExpect(jsonPath("$.archivedCurrent.hunt.title").value("Open here"));
    assertEquals("Carried hunt", huntService.getHunt().getTitle());
    assertEquals(2, dogService.getDogTotal());

    // And a file chosen by hand, opened over it.
    dogService.clear();
    huntRepository.deleteAll();
    hunt("Open here again", "5");
    mvc.perform(multipart("/data/transfer/open").file(new MockMultipartFile("file", "carried.db", "application/octet-stream", bytes)))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.hunt.title").value("Carried hunt"))
        .andExpect(jsonPath("$.archivedCurrent.hunt.title").value("Open here again"));
    assertEquals("Carried hunt", huntService.getHunt().getTitle());
    mvc.perform(post("/data/transfer/open"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Choose a file first."));
    assertTrue(Files.exists(exported), "the file on the drive is left as it is");
  }
}
