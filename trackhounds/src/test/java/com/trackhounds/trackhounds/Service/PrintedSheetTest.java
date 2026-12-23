package com.trackhounds.trackhounds.Service;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;

import jakarta.transaction.Transactional;

/**
 * The figures on the sheets printed at a 2026 hunt (Daily Score Sheet and Top 40
 * Grand Total Points, sent by the author on 2026-11-30) come out the same here.
 * Dog numbers and scores are the ones on the sheets; names, owners and towns
 * are made up. They settled two rules (docs/LOGIC_REVIEW.md Q33 and Q34):
 * endurance keeps its half points, and a scratched dog keeps its daily scores
 * but has 0 for every total of the hunt and is not placed.
 * <p>
 * Each dog's speed and drive for a day is entered as one cross worth that
 * many points; the hunt counts every cross (scoring interval 0).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PrintedSheetTest {

  @Autowired
  private DogService dogService;
  @Autowired
  private ReportDatasetService datasets;
  @Autowired
  private ReportService reportService;
  @Autowired
  private JudgeRepository judgeRepository;
  @Autowired
  private DaysRepository daysRepository;
  @Autowired
  private HuntRepository huntRepository;
  @Autowired
  private MockMvc mvc;

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(1, "", "Judge One"));
    HuntEntity hunt = new HuntEntity("Printed sheet hunt", "November 2026", StakeType.ALL_AGE, 0);
    hunt.setHuntDays(3);
    huntRepository.save(hunt);
  }

  /** Dogs 1, 2, 4, 8 and 13 with the speed and drive the sheet shows for each day. */
  private void sheetDogs() {
    DogEntity one = new DogEntity("1", "One", StakeType.ALL_AGE, "Owner One", "Sire", "Dam");
    one.setOwnerTown("Ocala");
    one.setOwnerState("FL");
    dogService.createDogs(List.of(
        one,
        new DogEntity("2", "Two", StakeType.ALL_AGE, "Owner Two", "Sire", "Dam"),
        new DogEntity("4", "Four", StakeType.ALL_AGE, "Owner", "Sire", "Dam"),
        new DogEntity("8", "Eight", StakeType.ALL_AGE, "Owner", "Sire", "Dam"),
        new DogEntity("13", "Thirteen", StakeType.ALL_AGE, "Owner Thirteen", "Sire", "Dam")));
    day(1, new int[] { 1, 2, 4, 8, 13 }, new int[] { 455, 580, 305, 490, 530 });
    day(2, new int[] { 1, 2, 4, 8, 13 }, new int[] { 730, 715, 425, 650, 850 });
    day(3, new int[] { 1, 2, 8, 13 }, new int[] { 970, 685, 320, 635 });
    scratch("4", 3, LocalTime.of(6, 25), "Withdrawn by owner");
    scratch("8", 3, LocalTime.of(9, 39), "Injured");
  }

  private void day(int day, int[] dogs, int[] speedAndDrive) {
    for (int i = 0; i < dogs.length; i++) {
      dogService.createScore(new ScoreDto(day, "06:25", 1, "08:00", new int[] { dogs[i] }, new int[] { speedAndDrive[i] }, 0));
    }
  }

  private void scratch(String dog, int day, LocalTime time, String reason) {
    Scratch scratch = new Scratch();
    scratch.setDogNumber(dog);
    scratch.setDay(day);
    scratch.setTime(time);
    scratch.setJudgeNumber(1);
    scratch.setReason(reason);
    dogService.scratchDog(scratch);
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> sheetRow(String dogNumber) {
    List<Map<String, Object>> rows = (List<Map<String, Object>>) datasets.dataset("dogs", null, null, null, null, null).get("rows");
    return rows.stream().filter(row -> dogNumber.equals(row.get("number"))).findFirst().orElseThrow();
  }

  @Test
  void theDailyScoreSheetShowsTheSameFiguresAsThePrintedOne() {
    sheetDogs();

    Map<String, Object> one = sheetRow("1");
    assertAll("dog 1: 455, 730, 970 speed and drive",
        () -> assertEquals(List.of(455, 730, 970), List.of(one.get("sdDay1"), one.get("sdDay2"), one.get("sdDay3"))),
        () -> assertEquals(2155, one.get("speedAndDrive")),
        () -> assertEquals(45.5, one.get("enduranceDay1"), "ten percent of 455, the half point kept"),
        () -> assertEquals(146, one.get("enduranceDay2")),
        () -> assertEquals(291, one.get("enduranceDay3")),
        () -> assertEquals(482.5, one.get("endurance")),
        () -> assertEquals(2637.5, one.get("total"), "the grand total on the sheet"),
        () -> assertNull(one.get("scratch")));

    Map<String, Object> thirteen = sheetRow("13");
    assertAll("dog 13: day 3 endurance is 190.5, which the old sheet rounds to 191 in the cell",
        () -> assertEquals(53, thirteen.get("enduranceDay1")),
        () -> assertEquals(170, thirteen.get("enduranceDay2")),
        () -> assertEquals(190.5, thirteen.get("enduranceDay3")),
        () -> assertEquals(413.5, thirteen.get("endurance")),
        () -> assertEquals(2015, thirteen.get("speedAndDrive")),
        () -> assertEquals(2428.5, thirteen.get("total")));

    Map<String, Object> two = sheetRow("2");
    assertAll("dog 2",
        () -> assertEquals(1980, two.get("speedAndDrive")),
        () -> assertEquals(406.5, two.get("endurance")),
        () -> assertEquals(2386.5, two.get("total")));

    assertAll("no hunting or trailing score was given at this hunt: 0 for every dog and day",
        () -> assertEquals(List.of(0, 0, 0, 0), List.of(one.get("huntingDay1"), one.get("huntingDay2"), one.get("huntingDay3"), one.get("huntingTotal"))),
        () -> assertEquals(List.of(0, 0, 0, 0), List.of(one.get("trailingDay1"), one.get("trailingDay2"), one.get("trailingDay3"), one.get("trailingTotal"))));
  }

  @Test
  void aScratchedDogKeepsItsDaysButHasZeroForEveryTotalOfTheHunt() {
    sheetDogs();

    Map<String, Object> four = sheetRow("4");
    assertAll("dog 4, scratched before the cast of day 3",
        () -> assertEquals(List.of(305, 425, 0), List.of(four.get("sdDay1"), four.get("sdDay2"), four.get("sdDay3"))),
        () -> assertEquals(30.5, four.get("enduranceDay1")),
        () -> assertEquals(85, four.get("enduranceDay2")),
        () -> assertEquals(0, four.get("speedAndDrive")),
        () -> assertEquals(0, four.get("endurance")),
        () -> assertEquals(0, four.get("total")),
        () -> assertEquals("Withdrawn by owner (3) 06:25", four.get("scratch")),
        () -> assertNull(four.get("place")));

    Map<String, Object> eight = sheetRow("8");
    assertAll("dog 8, scratched during day 3 after scoring 320",
        () -> assertEquals(320, eight.get("sdDay3")),
        () -> assertEquals(96, eight.get("enduranceDay3")),
        () -> assertEquals(0, eight.get("total")),
        () -> assertEquals("Injured (3) 09:39", eight.get("scratch")));

    // What the dog earned is kept on record: taking the scratch back restores its standing.
    assertEquals(305 + 30.5 + 425 + 85, dogService.getDogByNumber("4").getPoints());
    Long scratchId = dogService.getScratches().stream().filter(s -> "4".equals(s.getDogNumber())).findFirst().orElseThrow().getId();
    dogService.deleteScratch(scratchId);
    assertAll("un-scratched",
        () -> assertEquals(845.5, sheetRow("4").get("total")),
        () -> assertEquals(4, sheetRow("4").get("place")));
  }

  /**
   * Asked for on 2026-12-23: the Daily score sheet shows the score of a
   * scratched dog instead of 0, with the scratch beside it. The sheet prints
   * the "earned" totals; the standing totals, which the placings read, are 0
   * as before.
   */
  @Test
  @SuppressWarnings("unchecked")
  void theDailyScoreSheetShowsWhatAScratchedDogEarned() {
    sheetDogs();

    Map<String, Object> four = sheetRow("4");
    assertAll("dog 4, scratched before the cast of day 3: 305 and 425 with their endurance",
        () -> assertEquals(730, four.get("earnedSpeedAndDrive")),
        () -> assertEquals(115.5, four.get("earnedEndurance")),
        () -> assertEquals(845.5, four.get("earnedTotal")),
        () -> assertEquals(0, four.get("earnedHuntingTotal")),
        () -> assertEquals(0, four.get("earnedTrailingTotal")),
        () -> assertEquals("Withdrawn by owner (3) 06:25", four.get("scratch"), "the sign that the dog is out"),
        () -> assertEquals(0, four.get("total"), "it still stands on 0"),
        () -> assertNull(four.get("place"), "and is not placed"));

    Map<String, Object> eight = sheetRow("8");
    assertAll("dog 8, scratched during day 3 after scoring 320",
        () -> assertEquals(1460, eight.get("earnedSpeedAndDrive")),
        () -> assertEquals(275, eight.get("earnedEndurance")),
        () -> assertEquals(1735, eight.get("earnedTotal")),
        () -> assertEquals(0, eight.get("total")));

    Map<String, Object> one = sheetRow("1");
    assertAll("a dog that is still in has the same figures in both",
        () -> assertEquals(one.get("speedAndDrive"), one.get("earnedSpeedAndDrive")),
        () -> assertEquals(one.get("endurance"), one.get("earnedEndurance")),
        () -> assertEquals(2637.5, one.get("earnedTotal")),
        () -> assertEquals(one.get("total"), one.get("earnedTotal")));

    List<Map<String, Object>> columns = (List<Map<String, Object>>) datasets.dataset("dogs", null, null, null, null, null).get("columns");
    List<Object> keys = columns.stream().map(column -> column.get("key")).toList();
    assertTrue(keys.containsAll(List.of("earnedHuntingTotal", "earnedTrailingTotal", "earnedSpeedAndDrive", "earnedEndurance", "earnedTotal")),
        "a custom sheet can pick the earned totals too");
  }

  @Test
  void grandTotalPointsPlacesOnlyDogsThatAreStillIn() {
    sheetDogs();

    List<Map<String, Object>> overall = dogService.getTopScoringDogsOverall(40);
    assertAll("the Grand total points order: 1, 13, 2; the scratched dogs follow on 0",
        () -> assertEquals(List.of("1", "13", "2"), overall.stream().limit(3).map(row -> row.get("dogNumber")).toList()),
        () -> assertEquals(List.of(2637.5, 2428.5, 2386.5), overall.stream().limit(3).map(row -> row.get("totalPoints")).toList()),
        () -> assertEquals(List.of(0, 0), overall.stream().skip(3).map(row -> row.get("totalPoints")).toList()),
        () -> assertTrue(overall.stream().skip(3).allMatch(row -> Boolean.TRUE.equals(row.get("scratched")))),
        () -> assertEquals(1735.0, ((Number) overall.stream().filter(row -> "8".equals(row.get("dogNumber"))).findFirst().orElseThrow().get("earnedPoints")).doubleValue(),
            "490 + 49, 650 + 130 and 320 + 96 were earned before the scratch"));

    assertAll("places go to the three dogs still in",
        () -> assertEquals(1, sheetRow("1").get("place")),
        () -> assertEquals(2, sheetRow("13").get("place")),
        () -> assertEquals(3, sheetRow("2").get("place")),
        () -> assertNull(sheetRow("8").get("place")));

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> placings = (List<Map<String, Object>>) reportService.getHuntSummary().get("placings");
    assertEquals(List.of("1", "13", "2"), placings.stream().map(row -> row.get("dogNumber")).toList(), "the hunt summary places the same three");
  }

  @Test
  void theRankingOfOneDayStillCountsADogThatWasScratchedLater() {
    sheetDogs();
    // "Rank by speed and drive only" for day 1 on the printed sheets lists dogs scratched on day 3.
    List<Map<String, Object>> dayOne = dogService.getTopScoringDogsByDay(1, 10);
    assertAll(
        () -> assertEquals(List.of("2", "13", "8", "1", "4"), dayOne.stream().map(row -> row.get("dogNumber")).toList()),
        () -> assertEquals(List.of(580, 530, 490, 455, 305), dayOne.stream().map(row -> row.get("totalPoints")).toList()),
        () -> assertEquals(49, dayOne.get(2).get("endurance")),
        () -> assertEquals(500.5, dayOne.get(3).get("dayTotal")),
        () -> assertEquals(true, dayOne.get(2).get("scratched")));
  }

  @Test
  void theOwnersTownAndStateAreStoredAndPrinted() throws Exception {
    sheetDogs();
    assertAll(
        () -> assertEquals("Ocala, FL", sheetRow("1").get("ownerLocation")),
        () -> assertEquals("Ocala", sheetRow("1").get("ownerTown")),
        () -> assertEquals("FL", sheetRow("1").get("ownerState")),
        () -> assertNull(sheetRow("2").get("ownerLocation"), "nothing when neither is entered"));

    // As the pages send and read them.
    mvc.perform(post("/dogs").contentType(MediaType.APPLICATION_JSON)
        .content("[{\"number\":\"80\",\"name\":\"Eighty\",\"stake\":\"ALL_AGE\",\"owner\":\"Hilltop Kennels\","
            + "\"ownerTown\":\"Gainesville\",\"ownerState\":\"FL\",\"sire\":\"Sire\",\"dam\":\"Dam\"}]"))
        .andExpect(status().isOk());
    mvc.perform(get("/dogs/80").accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ownerTown").value("Gainesville"))
        .andExpect(jsonPath("$.ownerState").value("FL"));
    mvc.perform(put("/dogs").contentType(MediaType.APPLICATION_JSON)
        .content("{\"number\":\"80\",\"name\":\"Eighty\",\"stake\":\"ALL_AGE\",\"owner\":\"Hilltop Kennels\","
            + "\"ownerTown\":\"Gainesville\",\"ownerState\":\"\",\"sire\":\"\",\"dam\":\"\"}"))
        .andExpect(status().isOk());
    assertEquals("Gainesville", sheetRow("80").get("ownerLocation"), "the town alone when the state is empty");

    // Totals travel as plain numbers: whole when they are whole, with the fraction when not.
    mvc.perform(get("/dogs/scores/top/3/overall").accept(MediaType.APPLICATION_JSON))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].dogNumber").value("1"))
        .andExpect(jsonPath("$[0].totalPoints").value(2637.5))
        .andExpect(jsonPath("$[1].totalPoints").value(2428.5));
    mvc.perform(get("/dogs/1").accept(MediaType.APPLICATION_JSON))
        .andExpect(jsonPath("$.points").value(2637.5));
    assertFalse(sheetRow("1").get("sdDay1") instanceof Double, "speed and drive is always a whole number");
  }
}
