package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Exception.TrackHoundsAPIException;

/**
 * The look of the printed sheets (asked for on 2026-12-23, docs/LOGIC_REVIEW.md
 * Q53): a text size and the colours of the headings, kept as one JSON file in
 * the data folder so they stay through a new hunt.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ReportStyleServiceTest {

  @Autowired
  private ReportStyleService style;
  @Autowired
  private HuntService huntService;
  @Autowired
  private MockMvc mvc;

  @BeforeEach
  @AfterEach
  void clean() throws IOException {
    Files.deleteIfExists(style.file());
  }

  @Test
  void withoutSavedOptionsTheSheetsHaveTheirUsualLook() {
    Map<String, Object> look = style.get();
    assertAll(
        () -> assertEquals(ReportStyleService.defaults(), look),
        () -> assertEquals("STANDARD", look.get("textSize")),
        () -> assertEquals("#1f4d3a", look.get("sheetColor")),
        () -> assertTrue(look.keySet().containsAll(ReportStyleService.COLORS), "a colour for the sheet and for each of the four score groups"),
        () -> assertEquals(5, ReportStyleService.COLORS.stream().map(look::get).distinct().count(), "five different colours"),
        () -> assertFalse(Files.exists(style.file()), "reading writes nothing"));
  }

  @Test
  void optionsAreSavedAndReadBack() throws Exception {
    Map<String, Object> submitted = new LinkedHashMap<>();
    submitted.put("textSize", "larger");
    submitted.put("huntingColor", "#ABCDEF");
    Map<String, Object> saved = style.save(submitted);

    assertAll("what was given is saved, tidied; everything else keeps its usual value",
        () -> assertEquals("LARGER", saved.get("textSize")),
        () -> assertEquals("#abcdef", saved.get("huntingColor")),
        () -> assertEquals("#1f4d3a", saved.get("sheetColor")),
        () -> assertEquals(saved, style.get()),
        () -> assertTrue(Files.isRegularFile(style.file())));

    // A later save of one value keeps the others as they were saved.
    style.save(Map.of("enduranceColor", "#111111"));
    assertAll(
        () -> assertEquals("#111111", style.get().get("enduranceColor")),
        () -> assertEquals("#abcdef", style.get().get("huntingColor")),
        () -> assertEquals("LARGER", style.get().get("textSize")));
  }

  @Test
  void aValueThatIsNotASizeOrAColourIsRefusedAndNothingIsSaved() throws Exception {
    style.save(Map.of("sheetColor", "#222222"));

    Map<String, Object> wrong = new LinkedHashMap<>();
    wrong.put("textSize", "HUGE");
    wrong.put("sheetColor", "green");
    wrong.put("trailingColor", "#12345");
    wrong.put("huntingColor", "#333333");
    TrackHoundsAPIException refused = assertThrows(TrackHoundsAPIException.class, () -> style.save(wrong));
    assertAll("each wrong value is named, and the good one beside them is not saved either",
        () -> assertEquals(java.util.Set.of("textSize", "sheetColor", "trailingColor"), refused.getFields().keySet()),
        () -> assertEquals("#222222", style.get().get("sheetColor")),
        () -> assertEquals("#2e6b4f", style.get().get("huntingColor")),
        () -> assertEquals("STANDARD", style.get().get("textSize")));
  }

  @Test
  void aFileThatCannotBeReadLeavesTheUsualLook() throws Exception {
    Files.createDirectories(style.file().getParent());
    Files.writeString(style.file(), "this is not JSON");
    assertEquals(ReportStyleService.defaults(), style.get());

    // One value changed by hand to something that is not a colour: that value alone falls back.
    Files.writeString(style.file(), "{\"sheetColor\":\"#123456\",\"trailingColor\":\"blue\",\"textSize\":\"SMALLER\",\"somethingElse\":1}");
    Map<String, Object> look = style.get();
    assertAll(
        () -> assertEquals("#123456", look.get("sheetColor")),
        () -> assertEquals("#8a5a12", look.get("trailingColor")),
        () -> assertEquals("SMALLER", look.get("textSize")),
        () -> assertFalse(look.containsKey("somethingElse")));
  }

  @Test
  void theOptionsStayWhenANewHuntIsStarted() throws Exception {
    style.save(Map.of("speedAndDriveColor", "#4b3b8f", "textSize", "SMALLER"));
    huntService.createHunt(new HuntEntity("One hunt", "2026", StakeType.ALL_AGE, 10));
    huntService.createHunt(new HuntEntity("The next hunt", "2027", StakeType.ALL_AGE, 10));
    assertAll(
        () -> assertEquals("#4b3b8f", style.get().get("speedAndDriveColor")),
        () -> assertEquals("SMALLER", style.get().get("textSize")));
  }

  @Test
  void thePageReadsAndSavesTheOptions() throws Exception {
    mvc.perform(get("/reports/style").accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.textSize").value("STANDARD"))
        .andExpect(jsonPath("$.enduranceColor").value("#8e2e2e"));

    mvc.perform(put("/reports/style").contentType(MediaType.APPLICATION_JSON)
        .content("{\"textSize\":\"SMALLER\",\"sheetColor\":\"#111111\",\"huntingColor\":\"#2e6b4f\",\"trailingColor\":\"#8a5a12\","
            + "\"speedAndDriveColor\":\"#1f4e79\",\"enduranceColor\":\"#7a2e5c\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.sheetColor").value("#111111"));

    mvc.perform(get("/reports/style").accept(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.textSize").value("SMALLER"))
        .andExpect(jsonPath("$.enduranceColor").value("#7a2e5c"));

    mvc.perform(put("/reports/style").contentType(MediaType.APPLICATION_JSON).content("{\"sheetColor\":\"red\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.sheetColor").exists());
  }
}
