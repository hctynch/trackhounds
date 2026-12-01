package com.trackhounds.trackhounds.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.CategoryScoreRepository;
import com.trackhounds.trackhounds.Repository.DaysRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;
import com.trackhounds.trackhounds.Service.DogService;

import jakarta.transaction.Transactional;

/**
 * The hunting and trailing endpoints and the stake-change preview as the UI
 * sends and reads them (the JSON names are the contract).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CategoryScoreControllerTest {

  @Autowired
  private MockMvc mvc;
  @Autowired
  private DogService dogService;
  @Autowired
  private CategoryScoreRepository categoryScoreRepository;
  @Autowired
  private JudgeRepository judgeRepository;
  @Autowired
  private DaysRepository daysRepository;
  @Autowired
  private HuntRepository huntRepository;

  @BeforeEach
  void setUp() {
    dogService.clear();
    daysRepository.deleteAll();
    judgeRepository.deleteAll();
    huntRepository.deleteAll();
    judgeRepository.save(new JudgeEntity(3, "", "Jo Judge"));
    HuntEntity hunt = new HuntEntity("Endpoint hunt", "2026", StakeType.DUAL, 10);
    hunt.setStakeRange(new int[] { 1, 100, 100, 100 });
    hunt.setStakeTypeRange(new StakeType[] { StakeType.ALL_AGE, StakeType.DERBY, StakeType.DERBY, StakeType.DERBY });
    huntRepository.save(hunt);
    dogService.createDogs(List.of(
        new DogEntity("12", "Rex", StakeType.ALL_AGE, "Ann Owner", "Sire", "Dam"),
        new DogEntity("60", "Belle", StakeType.ALL_AGE, "Bo Owner", "Sire", "Dam")));
  }

  @Test
  void aScoreCanBeEnteredListedCorrectedAndRemoved() throws Exception {
    mvc.perform(post("/category-scores").contentType(MediaType.APPLICATION_JSON)
        .content("{\"category\":\"HUNTING\",\"day\":1,\"time\":\"0715\",\"judgeNumber\":3,\"dogNumber\":\"12\",\"points\":10}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.category").value("HUNTING"))
        .andExpect(jsonPath("$.day").value(1))
        .andExpect(jsonPath("$.time").value("07:15:00"))
        .andExpect(jsonPath("$.judgeNumber").value(3))
        .andExpect(jsonPath("$.judgeName").value("Jo Judge"))
        .andExpect(jsonPath("$.dogNumber").value("12"))
        .andExpect(jsonPath("$.dogName").value("Rex"))
        .andExpect(jsonPath("$.stake").value("ALL_AGE"))
        .andExpect(jsonPath("$.scratched").value(false))
        .andExpect(jsonPath("$.points").value(10));
    Long id = categoryScoreRepository.findAll().get(0).getId();

    mvc.perform(post("/category-scores").contentType(MediaType.APPLICATION_JSON)
        .content("{\"category\":\"TRAILING\",\"day\":1,\"time\":\"\",\"judgeNumber\":8,\"dogNumber\":\"99\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.time").value("Enter the time the judge gave the score."))
        .andExpect(jsonPath("$.fields.judgeNumber").value("Judge does not exist."))
        .andExpect(jsonPath("$.fields.dogNumber").value("Dog 99 is not registered in this hunt."))
        .andExpect(jsonPath("$.fields.points").value("Enter the points."));

    mvc.perform(get("/category-scores").param("category", "HUNTING").param("day", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].id").value(id))
        .andExpect(jsonPath("$[0].points").value(10));
    mvc.perform(get("/category-scores").param("category", "trailing"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
    mvc.perform(get("/category-scores").param("category", "speed"))
        .andExpect(status().isBadRequest());
    mvc.perform(get("/category-scores/days"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].category").value("HUNTING"))
        .andExpect(jsonPath("$[0].day").value(1))
        .andExpect(jsonPath("$[0].scores").value(1));

    // The dog's total is the hunting points: what the dog list and the standings show.
    mvc.perform(get("/dogs/list"))
        .andExpect(jsonPath("$[0].number").value("12"))
        .andExpect(jsonPath("$[0].points").value(10.0));

    mvc.perform(put("/category-scores/" + id).contentType(MediaType.APPLICATION_JSON)
        .content("{\"category\":\"TRAILING\",\"day\":2,\"time\":\"08:30\",\"judgeNumber\":3,\"dogNumber\":\"60\",\"points\":7}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.category").value("TRAILING"))
        .andExpect(jsonPath("$.time").value("08:30:00"))
        .andExpect(jsonPath("$.dogName").value("Belle"));
    mvc.perform(get("/dogs/list"))
        .andExpect(jsonPath("$[0].points").value(0.0))
        .andExpect(jsonPath("$[1].points").value(7.0));

    mvc.perform(delete("/category-scores/" + id)).andExpect(status().isOk());
    assertEquals(0, categoryScoreRepository.count());
    mvc.perform(delete("/category-scores/" + id))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.fields.score").exists());
  }

  @Test
  void theDayRowsAndTheReportDatasetCarryHuntingAndTrailing() throws Exception {
    dogService.createScore(new ScoreDto(1, "07:00", 3, "07:05", new String[] { "12" }, new int[] { 30 }, 10));
    mvc.perform(post("/category-scores").contentType(MediaType.APPLICATION_JSON)
        .content("{\"category\":\"HUNTING\",\"day\":1,\"time\":\"07:15\",\"judgeNumber\":3,\"dogNumber\":\"12\",\"points\":10}"))
        .andExpect(status().isOk());
    mvc.perform(post("/category-scores").contentType(MediaType.APPLICATION_JSON)
        .content("{\"category\":\"TRAILING\",\"day\":1,\"time\":\"07:20\",\"judgeNumber\":3,\"dogNumber\":\"12\",\"points\":4}"))
        .andExpect(status().isOk());

    mvc.perform(get("/dogs/scores/day/1/top/10"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].dogNumber").value("12"))
        .andExpect(jsonPath("$[0].totalPoints").value(30))
        .andExpect(jsonPath("$[0].hunting").value(10))
        .andExpect(jsonPath("$[0].trailing").value(4))
        .andExpect(jsonPath("$[0].endurance").value(3))
        .andExpect(jsonPath("$[0].dayTotal").value(47));
    mvc.perform(get("/dogs/scores/top/10/overall"))
        .andExpect(jsonPath("$[0].totalPoints").value(47));

    mvc.perform(get("/reports/datasets/categoryScores").param("day", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rows.length()").value(2))
        .andExpect(jsonPath("$.rows[0].category").value("Hunting"))
        .andExpect(jsonPath("$.rows[0].time").value("07:15:00"))
        .andExpect(jsonPath("$.rows[1].category").value("Trailing"))
        .andExpect(jsonPath("$.rows[1].points").value(4));
    mvc.perform(get("/reports/datasets/dogs"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.rows[0].huntingDay1").value(10))
        .andExpect(jsonPath("$.rows[0].trailingTotal").value(4))
        .andExpect(jsonPath("$.rows[0].total").value(47));
  }

  @Test
  void theStakeChangeIsPreviewedThenAppliedWithTheHunt() throws Exception {
    // Dog 60 was registered as all age; derby should have started at 50.
    dogService.createScore(new ScoreDto(1, "07:00", 3, "07:05", new String[] { "12", "60" }, new int[] { 35, 30 }, 10));
    String corrected = "{\"title\":\"Endpoint hunt\",\"dates\":\"2026\",\"stake\":\"DUAL\",\"huntInterval\":10,\"pointStep\":5,"
        + "\"firstDogPoints\":35,\"huntDays\":4,\"packScoring\":false,\"packMinimumPoints\":15,"
        + "\"stakeTypeRange\":[\"ALL_AGE\",\"DERBY\",\"DERBY\",\"DERBY\"],\"stakeRange\":[1,50,50,50]}";

    mvc.perform(post("/hunt/stake-change").contentType(MediaType.APPLICATION_JSON).content(corrected))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dogs.length()").value(1))
        .andExpect(jsonPath("$.dogs[0].number").value("60"))
        .andExpect(jsonPath("$.dogs[0].name").value("Belle"))
        .andExpect(jsonPath("$.dogs[0].from").value("ALL_AGE"))
        .andExpect(jsonPath("$.dogs[0].to").value("DERBY"))
        .andExpect(jsonPath("$.crosses.length()").value(1))
        .andExpect(jsonPath("$.crosses[0].crossId").isNumber())
        .andExpect(jsonPath("$.crosses[0].day").value(1))
        .andExpect(jsonPath("$.crosses[0].time").value("07:05:00"))
        .andExpect(jsonPath("$.crosses[0].judgeNumber").value(3))
        .andExpect(jsonPath("$.crosses[0].points.length()").value(1))
        .andExpect(jsonPath("$.crosses[0].points[0].dogNumber").value("60"))
        .andExpect(jsonPath("$.crosses[0].points[0].from").value(30))
        .andExpect(jsonPath("$.crosses[0].points[0].to").value(35))
        .andExpect(jsonPath("$.kept.length()").value(0));
    assertEquals(StakeType.ALL_AGE, dogService.getDogByNumber("60").getStake(), "a preview changes nothing");

    mvc.perform(post("/hunt/stake-change").contentType(MediaType.APPLICATION_JSON).content(corrected.replace("\"Endpoint hunt\"", "\"\"")))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fields.title").exists());

    mvc.perform(put("/hunt").contentType(MediaType.APPLICATION_JSON).content(corrected))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.stakeRange[1]").value(50));
    assertEquals(StakeType.DERBY, dogService.getDogByNumber("60").getStake());
    assertEquals(38.5, dogService.getDogByNumber("60").getPoints());

    mvc.perform(post("/hunt/stake-change").contentType(MediaType.APPLICATION_JSON).content(corrected))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.dogs.length()").value(0))
        .andExpect(jsonPath("$.crosses.length()").value(0));
  }
}
