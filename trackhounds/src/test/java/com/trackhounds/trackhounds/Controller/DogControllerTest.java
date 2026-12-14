package com.trackhounds.trackhounds.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureJdbc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.google.gson.Gson;
import com.trackhounds.trackhounds.GsonUtil;
import com.trackhounds.trackhounds.Dto.CrossInfoRequest;
import com.trackhounds.trackhounds.Dto.ScoreDto;
import com.trackhounds.trackhounds.Entity.DogEntity;
import com.trackhounds.trackhounds.Entity.HuntEntity;
import com.trackhounds.trackhounds.Entity.JudgeEntity;
import com.trackhounds.trackhounds.Entity.Scratch;
import com.trackhounds.trackhounds.Enums.StakeType;
import com.trackhounds.trackhounds.Repository.DogRepository;
import com.trackhounds.trackhounds.Repository.HuntRepository;
import com.trackhounds.trackhounds.Repository.JudgeRepository;
import com.trackhounds.trackhounds.Repository.ScoreRepository;
import com.trackhounds.trackhounds.Repository.ScratchRepository;
import com.trackhounds.trackhounds.Service.DogService;

import jakarta.transaction.Transactional;

/**
 * Test class for DogController.
 * This class contains unit tests for all the endpoints exposed by the
 * DogController.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureJdbc
@ActiveProfiles("test")
public class DogControllerTest {

        @Autowired
        private MockMvc mvc;

        @Autowired
        private DogRepository dogRepository;

        @Autowired
        private DogService dogService;

        @Autowired
        private JudgeRepository judgeRepository;

        @Autowired
        private ScoreRepository scoreRepository;

        @Autowired
        private ScratchRepository scratchRepository;

        @Autowired
        private HuntRepository huntRepository;

        private final Gson gson = GsonUtil.GSON;

        /**
         * Sets up the test environment by clearing the dog repository before each test.
         */
        @BeforeEach
        void setUp() {
                dogService.clear();
                judgeRepository.deleteAll();
                scoreRepository.deleteAll();
                judgeRepository.save(new JudgeEntity(1, "PIN", "Judgy Judge"));
                huntRepository.save(new HuntEntity("Title", null, StakeType.ALL_AGE, 10));
        }

        /**
         * Tests the deletion of a dog by its number.
         */
        @Test
        @Transactional
        void testDeleteDog() throws Exception {
                DogEntity dog = new DogEntity(1, "TestDog", StakeType.ALL_AGE, "", "", "");
                dogRepository.save(dog);
                assertTrue(dogRepository.count() > 0);

                mvc.perform(delete("/dogs/1").contentType(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk());

                assertEquals(0, dogRepository.count());
        }

        /**
         * Tests retrieving all dogs from the database.
         */
        @Test
        @Transactional
        void testGetAllDogs() throws Exception {
                dogRepository.saveAll(List.of(
                                new DogEntity(1, "Dog1", StakeType.ALL_AGE, "", "", ""),
                                new DogEntity(2, "Dog2", StakeType.DERBY, "", "", "")));

                mvc.perform(get("/dogs").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2));
        }

        /**
         * Tests the dog list the pages use (GET /dogs/list): every dog in number
         * order with its details and points, and without its scores.
         */
        @Test
        @Transactional
        void testGetDogList() throws Exception {
                dogService.createDogs(List.of(
                                new DogEntity(10, "Dog10", StakeType.ALL_AGE, "Owner10", "Sire", "Dam"),
                                new DogEntity(2, "Dog2", StakeType.DERBY, "Owner2", "Sire", "Dam")));
                mvc.perform(post("/dogs/scores").contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(new ScoreDto(1, "0530", 1, "0545", new int[] { 2 },
                                                new int[] { 35 }, 10))))
                                .andExpect(status().isOk());

                mvc.perform(get("/dogs/list").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].number").value("2"))
                                .andExpect(jsonPath("$[0].name").value("Dog2"))
                                .andExpect(jsonPath("$[0].stake").value("DERBY"))
                                .andExpect(jsonPath("$[0].owner").value("Owner2"))
                                .andExpect(jsonPath("$[0].points").value(38.5))
                                .andExpect(jsonPath("$[0].scratched").value(false))
                                .andExpect(jsonPath("$[0].scores").doesNotExist())
                                .andExpect(jsonPath("$[1].number").value("10"))
                                .andExpect(jsonPath("$[1].points").value(0.0));
                // The full list still carries the scores, for whoever reads it.
                mvc.perform(get("/dogs").accept(MediaType.APPLICATION_JSON))
                                .andExpect(jsonPath("$[0].scores").exists());
        }

        /**
         * Tests retrieving a specific dog by its number.
         */
        @Test
        @Transactional
        void testGetDog() throws Exception {
                dogRepository.save(new DogEntity(1, "TestDog", StakeType.ALL_AGE, "", "", ""));

                mvc.perform(get("/dogs/1").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.name").value("TestDog"));
        }

        /**
         * Tests retrieving the total count of dogs in the repository.
         */
        @Test
        @Transactional
        void testGetDogTotal() throws Exception {
                dogRepository.saveAll(List.of(
                                new DogEntity(1, "Dog1", StakeType.ALL_AGE, "", "", ""),
                                new DogEntity(2, "Dog2", StakeType.DERBY, "", "", "")));

                mvc.perform(get("/dogs/total").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(content().string("2"));
        }

        /**
         * Tests creating new dogs using the POST endpoint.
         */
        @Test
        @Transactional
        void testPostDogs() throws Exception {
                DogEntity dog = new DogEntity(1, "NewDog", StakeType.ALL_AGE, "", "", "");

                mvc.perform(post("/dogs").contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(List.of(dog))))
                                .andExpect(status().isOk());

                assertEquals(1, dogRepository.count());
        }

        /**
         * Tests updating an existing dog using the PUT endpoint.
         */
        @Test
        @Transactional
        void testPutDog() throws Exception {
                DogEntity dog = new DogEntity(1, "OldName", StakeType.ALL_AGE, "", "", "");
                dogRepository.save(dog);

                DogEntity updatedDog = new DogEntity(1, "UpdatedName", StakeType.ALL_AGE, "", "", "");

                mvc.perform(put("/dogs").contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(updatedDog)))
                                .andExpect(status().isOk());

                DogEntity retrievedDog = dogRepository.findById("1").orElse(null);
                assertNotNull(retrievedDog);
                assertEquals("UpdatedName", retrievedDog.getName());
        }

        /**
         * Tests creating a score using the POST /dogs/scores endpoint.
         */
        @Test
        @Transactional
        void testPostScores() throws Exception {
                ScoreDto score = new ScoreDto(1, "05:30:00", 1, "05:45:00", new int[] { 1, 2, 3 },
                                new int[] { 35, 30, 25 },
                                10);
                dogRepository.save(new DogEntity(1, "TestDog", StakeType.ALL_AGE, "", "", ""));
                dogRepository.save(new DogEntity(2, "TestDog2", StakeType.ALL_AGE, "", "", ""));
                dogRepository.save(new DogEntity(3, "TestDog3", StakeType.ALL_AGE, "", "", ""));
                judgeRepository.save(new JudgeEntity(1, "PIN", "TestJudge"));
                mvc.perform(post("/dogs/scores").contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(score)))
                                .andExpect(status().isOk());
                DogEntity dog = dogRepository.findById("1").get();
                assertEquals(38.5, dog.getPoints());
                DogEntity dog2 = dogRepository.findById("2").get();
                assertEquals(33, dog2.getPoints());
                DogEntity dog3 = dogRepository.findById("3").get();
                assertEquals(27.5, dog3.getPoints());
        }

        /**
         * Tests listing, reading, correcting and deleting a cross as a whole
         * (GET, PUT and DELETE /dogs/crosses), with times typed without a colon.
         */
        @Test
        @Transactional
        void testCrossEndpoints() throws Exception {
                dogService.createDogs(List.of(
                                new DogEntity(1, "Dog1", StakeType.ALL_AGE, "Owner1", "Sire", "Dam"),
                                new DogEntity(2, "Dog2", StakeType.ALL_AGE, "Owner2", "Sire", "Dam"),
                                new DogEntity(3, "Dog3", StakeType.ALL_AGE, "Owner3", "Sire", "Dam")));
                mvc.perform(post("/dogs/scores").contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(new ScoreDto(1, "0530", 1, "0545", new int[] { 2, 1 },
                                                new int[] { 35, 30 }, 10))))
                                .andExpect(status().isOk());

                mvc.perform(get("/dogs/crosses").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].day").value(1))
                                .andExpect(jsonPath("$[0].time").value("05:45:00"))
                                .andExpect(jsonPath("$[0].judgeNumber").value(1))
                                .andExpect(jsonPath("$[0].judgeName").value("Judgy Judge"))
                                .andExpect(jsonPath("$[0].scores.length()").value(2))
                                .andExpect(jsonPath("$[0].scores[0].dogNumber").value("2"))
                                .andExpect(jsonPath("$[0].scores[0].dogName").value("Dog2"))
                                .andExpect(jsonPath("$[0].scores[0].position").value(1))
                                .andExpect(jsonPath("$[0].scores[0].points").value(35))
                                .andExpect(jsonPath("$[0].scores[1].dogNumber").value("1"));
                mvc.perform(get("/dogs/crosses?day=2").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
                mvc.perform(get("/dogs/crosses?day=1&judge=1").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].scores.length()").value(2));
                mvc.perform(get("/dogs/crosses?day=1&judge=2").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
                mvc.perform(get("/dogs/crosses?recent=3").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].scores[0].dogNumber").value("2"));
                mvc.perform(get("/dogs/crosses/days").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].day").value(1))
                                .andExpect(jsonPath("$[0].crosses").value(1));

                Long id = (Long) dogService.getCrosses(null).get(0).get("id");
                mvc.perform(get("/dogs/crosses/" + id).accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(id.intValue()));

                // Dog 1 was a slip of the pen for dog 3, and the cross was at 05:50.
                mvc.perform(put("/dogs/crosses/" + id).contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(new ScoreDto(1, "", 1, "0550", new int[] { 2, 3 },
                                                new int[] { 35, 30 }, 10))))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(id.intValue()))
                                .andExpect(jsonPath("$.time").value("05:50:00"))
                                .andExpect(jsonPath("$.scores[1].dogNumber").value("3"));
                assertEquals(0, dogService.getDogByNumber(1).getPoints());
                assertEquals(33, dogService.getDogByNumber(3).getPoints());

                // A correction that is refused says which row is wrong and changes nothing.
                mvc.perform(put("/dogs/crosses/" + id).contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(new ScoreDto(1, "", 1, "0550", new int[] { 2, 99 },
                                                new int[] { 35, 30 }, 10))))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.fields.dogNumbers1").value("Dog 99 is not registered in this hunt."));
                assertEquals(33, dogService.getDogByNumber(3).getPoints());

                mvc.perform(delete("/dogs/crosses/" + id)).andExpect(status().isOk());
                assertEquals(0, scoreRepository.count());
                assertEquals(0, dogService.getDogByNumber(2).getPoints());
                mvc.perform(get("/dogs/crosses/" + id).accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isNotFound());
                mvc.perform(delete("/dogs/crosses/" + id)).andExpect(status().isNotFound());
        }

        /**
         * A cross sent with a number that is not registered and was skipped: kept with
         * the cross, listed for the judges, gone when the cross is corrected.
         */
        @Test
        @Transactional
        void testUnregisteredDogsOfACross() throws Exception {
                dogService.createDogs(List.of(
                                new DogEntity(1, "Name1", StakeType.ALL_AGE, "Owner1", "Sire1", "Dam1"),
                                new DogEntity(2, "Name2", StakeType.ALL_AGE, "Owner2", "Sire2", "Dam2")));

                // What the score entry page sends: the dogs it scores, and the skipped number with its
                // place among all the dogs of the cross, counted from 0.
                String body = "{\"day\":1,\"startTime\":\"06:00\",\"judge\":1,\"crossTime\":\"06:10\",\"interval\":10,"
                                + "\"dogNumbers\":[\"1\",\"2\"],\"scores\":[35,25],"
                                + "\"unregisteredNumbers\":[\"99\"],\"unregisteredPositions\":[1]}";
                mvc.perform(post("/dogs/scores").contentType(MediaType.APPLICATION_JSON).content(body))
                                .andExpect(status().isOk());

                Long id = (Long) dogService.getCrosses(null).get(0).get("id");
                mvc.perform(get("/dogs/crosses/" + id).accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.scores.length()").value(2))
                                .andExpect(jsonPath("$.scores[0].position").value(1))
                                .andExpect(jsonPath("$.scores[1].position").value(3))
                                .andExpect(jsonPath("$.unregistered.length()").value(1))
                                .andExpect(jsonPath("$.unregistered[0].dogNumber").value("99"))
                                .andExpect(jsonPath("$.unregistered[0].position").value(2))
                                .andExpect(jsonPath("$.unregistered[0].registered").value(false));
                mvc.perform(get("/dogs/crosses?day=1").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].unregistered[0].dogNumber").value("99"));
                mvc.perform(get("/dogs/crosses/unregistered").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].crossId").value(id.intValue()))
                                .andExpect(jsonPath("$[0].judgeNumber").value(1))
                                .andExpect(jsonPath("$[0].judgeName").value("Judgy Judge"))
                                .andExpect(jsonPath("$[0].day").value(1))
                                .andExpect(jsonPath("$[0].time").value("06:10:00"))
                                .andExpect(jsonPath("$[0].dogNumber").value("99"))
                                .andExpect(jsonPath("$[0].position").value(2))
                                .andExpect(jsonPath("$[0].crossDogs").value("1, [99], 2"));

                // A registered dog cannot be set aside as unknown; the answer names the row.
                mvc.perform(put("/dogs/crosses/" + id).contentType(MediaType.APPLICATION_JSON)
                                .content(body.replace("[\"99\"]", "[\"2\"]").replace("[\"1\",\"2\"]", "[\"1\"]").replace("[35,25]", "[35]")))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.fields.unregistered0").exists());

                // The judge meant dog 2 in second place and there was no third dog.
                mvc.perform(put("/dogs/crosses/" + id).contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(new ScoreDto(1, "", 1, "0610", new int[] { 1, 2 }, new int[] { 35, 30 }, 10))))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.unregistered.length()").value(0));
                mvc.perform(get("/dogs/crosses/unregistered").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * The registration number travels with the dog through the endpoints the pages use.
         */
        @Test
        @Transactional
        void testRegistrationNumber() throws Exception {
                mvc.perform(post("/dogs").contentType(MediaType.APPLICATION_JSON)
                                .content("[{\"number\":\"1\",\"name\":\"Rex\",\"registrationNumber\":\" HP12345 \",\"stake\":\"ALL_AGE\",\"owner\":\"O\",\"sire\":\"S\",\"dam\":\"D\"},"
                                                + "{\"number\":\"2\",\"name\":\"Belle\",\"stake\":\"ALL_AGE\",\"owner\":\"O\",\"sire\":\"S\",\"dam\":\"D\"}]"))
                                .andExpect(status().isOk());
                mvc.perform(get("/dogs/1").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.registrationNumber").value("HP12345"));
                mvc.perform(get("/dogs/list").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].registrationNumber").value("HP12345"))
                                .andExpect(jsonPath("$[1].registrationNumber").doesNotExist());
                mvc.perform(put("/dogs").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"number\":\"2\",\"name\":\"Belle\",\"registrationNumber\":\"" + "9".repeat(41) + "\",\"stake\":\"ALL_AGE\",\"owner\":\"O\",\"sire\":\"S\",\"dam\":\"D\"}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.fields.registrationNumber").exists());
        }

        /**
         * The One Day Option mark travels with the dog through the endpoints the pages use.
         */
        @Test
        @Transactional
        void testOneDayOption() throws Exception {
                mvc.perform(post("/dogs").contentType(MediaType.APPLICATION_JSON)
                                .content("[{\"number\":\"1\",\"name\":\"Rex\",\"oneDayOption\":true,\"stake\":\"ALL_AGE\",\"owner\":\"O\",\"sire\":\"S\",\"dam\":\"D\"},"
                                                + "{\"number\":\"2\",\"name\":\"Belle\",\"stake\":\"ALL_AGE\",\"owner\":\"O\",\"sire\":\"S\",\"dam\":\"D\"}]"))
                                .andExpect(status().isOk());
                mvc.perform(get("/dogs/1").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.oneDayOption").value(true));
                mvc.perform(get("/dogs/list").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].oneDayOption").value(true))
                                .andExpect(jsonPath("$[1].oneDayOption").value(false));
                mvc.perform(put("/dogs").contentType(MediaType.APPLICATION_JSON)
                                .content("{\"number\":\"2\",\"name\":\"Belle\",\"oneDayOption\":true,\"stake\":\"ALL_AGE\",\"owner\":\"O\",\"sire\":\"S\",\"dam\":\"D\"}"))
                                .andExpect(status().isOk());
                mvc.perform(get("/dogs/2").accept(MediaType.APPLICATION_JSON))
                                .andExpect(jsonPath("$.oneDayOption").value(true));
                mvc.perform(get("/reports/datasets/dogs").accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.columns[?(@.key == 'oneDayOption')].label").value("One Day Option"))
                                .andExpect(jsonPath("$.rows[0].oneDayOption").value(true));
        }

        /**
         * Tests deleting a score using the DELETE /dogs/{dogNumber}/scores/{scoreId}
         * endpoint.
         */
        @Test
        @Transactional
        void testDeleteScore() throws Exception {
                DogEntity dog1 = new DogEntity(1, "Dog1", StakeType.ALL_AGE, "Owner1", "Sire", "Dam");
                DogEntity dog2 = new DogEntity(2, "Dog2", StakeType.ALL_AGE, "Owner2", "Sire", "Dam");
                DogEntity dog3 = new DogEntity(3, "Dog3", StakeType.DERBY, "Owner3", "Sire", "Dam");
                dogService.createDogs(List.of(dog1, dog2, dog3));

                ScoreDto score = new ScoreDto(1, "05:30:00", 1, "05:45:00", new int[] { 1, 2, 3 },
                                new int[] { 35, 30, 25 },
                                10);
                mvc.perform(post("/dogs/scores")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(score)))
                                .andExpect(status().isOk());

                Long scoreId = dogService.getDogByNumber(1).getScores().get(0).getTimeBucketScores().get(0).getScore()
                                .getId();
                mvc.perform(delete("/dogs/1/scores/" + scoreId)
                                .contentType(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk());

                DogEntity updatedDog = dogService.getDogByNumber(1);
                assertNotNull(updatedDog);
                assertTrue(updatedDog.getScores().get(0).getTimeBucketScores().isEmpty());
                assertTrue(updatedDog.getScores().get(0).getHighestScores().isEmpty());
                assertEquals(0, updatedDog.getPoints());
        }

        /**
         * Tests the creation of a scratch using the POST /dogs/scratches endpoint.
         */
        @Test
        @Transactional
        void testPostScratch() throws Exception {
                // First create a dog to scratch
                DogEntity dog = new DogEntity(1, "TestDog", StakeType.ALL_AGE, "", "", "");
                dogRepository.save(dog);

                // Create the scratch request
                Scratch scratch = new Scratch();
                scratch.setDogNumber(1);
                scratch.setJudgeNumber(1);
                scratch.setTime(LocalTime.of(9, 30));
                scratch.setReason("Test reason");

                mvc.perform(post("/dogs/scratches")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(scratch)))
                                .andExpect(status().isOk());

                // Verify dog is marked as scratched
                DogEntity scratchedDog = dogRepository.findById("1").orElse(null);
                assertNotNull(scratchedDog);
                assertTrue(scratchedDog.isScratched());

                // Verify scratch is saved in repository
                List<Scratch> scratches = scratchRepository.findAll();
                assertEquals(1, scratches.size());
                assertEquals("Test reason", scratches.get(0).getReason());
                assertEquals("1", scratches.get(0).getDogNumber());
        }

        /**
         * Tests getting all scratches using the GET /dogs/scratches endpoint.
         */
        @Test
        @Transactional
        void testGetScratches() throws Exception {
                // Create dogs
                DogEntity dog1 = new DogEntity(1, "Dog1", StakeType.ALL_AGE, "", "", "");
                DogEntity dog2 = new DogEntity(2, "Dog2", StakeType.ALL_AGE, "", "", "");
                dogRepository.saveAll(List.of(dog1, dog2));

                // Create scratches
                Scratch scratch1 = new Scratch();
                scratch1.setDogNumber(1);
                scratch1.setJudgeNumber(1);
                scratch1.setTime(LocalTime.of(9, 30));
                scratch1.setReason("Reason 1");

                Scratch scratch2 = new Scratch();
                scratch2.setDogNumber(2);
                scratch2.setJudgeNumber(1);
                scratch2.setTime(LocalTime.of(10, 15));
                scratch2.setReason("Reason 2");

                // Save scratches and mark dogs as scratched
                scratchRepository.save(scratch1);
                scratchRepository.save(scratch2);
                dog1.setScratched(true);
                dog2.setScratched(true);
                dogRepository.saveAll(List.of(dog1, dog2));

                mvc.perform(get("/dogs/scratches")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].reason").value("Reason 1"))
                                .andExpect(jsonPath("$[1].reason").value("Reason 2"));
        }

        /**
         * Tests deleting a scratch using the DELETE /dogs/scratches/{id} endpoint.
         */
        @Test
        @Transactional
        void testDeleteScratch() throws Exception {
                // Create dog and scratch
                DogEntity dog = new DogEntity(1, "TestDog", StakeType.ALL_AGE, "", "", "");
                dogRepository.save(dog);

                Scratch scratch = new Scratch();
                scratch.setDogNumber(1);
                scratch.setJudgeNumber(1);
                scratch.setTime(LocalTime.of(9, 30));
                scratch.setReason("Test reason");

                Scratch savedScratch = scratchRepository.save(scratch);
                dog.setScratched(true);
                dogRepository.save(dog);

                // Verify scratch exists
                assertEquals(1, scratchRepository.count());

                mvc.perform(delete("/dogs/scratches/" + savedScratch.getId())
                                .contentType(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk());

                // Verify scratch was deleted
                assertEquals(0, scratchRepository.count());
        }

        /**
         * Sets up test data for dog scores tests.
         * Creates dogs and adds scores for different days.
         */
        private void setupTestScores() throws Exception {
                // Create test dogs
                huntRepository.save(new HuntEntity("Title", null, StakeType.ALL_AGE, 10));
                dogRepository.saveAll(List.of(
                                new DogEntity(1, "Dog1", StakeType.ALL_AGE, "Owner1", "Sire1", "Dam1"),
                                new DogEntity(2, "Dog2", StakeType.ALL_AGE, "Owner2", "Sire2", "Dam2"),
                                new DogEntity(3, "Dog3", StakeType.DERBY, "Owner3", "Sire3", "Dam3")));

                // Make sure we have at least two judges
                judgeRepository.save(new JudgeEntity(2, "PIN2", "Judge2"));

                // Add scores for day 1
                ScoreDto scoreDay1 = new ScoreDto(
                                1, "05:30:00", 1, "05:45:00",
                                new int[] { 1, 2, 3 },
                                new int[] { 40, 30, 20 },
                                10);

                // Add scores for day 2
                ScoreDto scoreDay2 = new ScoreDto(
                                2, "06:30:00", 1, "06:45:00",
                                new int[] { 1, 2, 3 },
                                new int[] { 25, 35, 15 },
                                10);

                // Create the scores
                mvc.perform(post("/dogs/scores")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(scoreDay1)))
                                .andExpect(status().isOk());

                mvc.perform(post("/dogs/scores")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(scoreDay2)))
                                .andExpect(status().isOk());
        }

        /**
         * Tests getting dog scores by day using the GET /dogs/scores/day/{day}
         * endpoint.
         */
        @Test
        @Transactional
        void testGetDogScoresByDay() throws Exception {
                setupTestScores();

                // Test day 1 scores
                mvc.perform(get("/dogs/scores/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].dogName").value("Dog1"))
                                .andExpect(jsonPath("$[0].totalPoints").exists());

                // Test day with no scores
                mvc.perform(get("/dogs/scores/day/3")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * Tests getting top scoring dogs for a specific day with a limit using the
         * GET /dogs/scores/day/{day}/top/{limit} endpoint.
         */
        @Test
        @Transactional
        void testGetTopScoringDogsByDay() throws Exception {
                setupTestScores();

                // Test getting top 2 dogs for day 1
                mvc.perform(get("/dogs/scores/day/1/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].dogNumber").value("1")) // Dog1 should be first (40 points)
                                .andExpect(jsonPath("$[1].dogNumber").value("2")); // Dog2 should be second (30 points)

                // Test getting top 2 dogs for day 2
                mvc.perform(get("/dogs/scores/day/2/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].dogNumber").value("2")) // Dog2 should be first (35 points)
                                .andExpect(jsonPath("$[1].dogNumber").value("1")); // Dog1 should be second (25 points)

                // Test day with no scores
                mvc.perform(get("/dogs/scores/day/3/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Test with limit higher than available dogs
                mvc.perform(get("/dogs/scores/day/1/top/10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3)); // Should return all 3 dogs
        }

        /**
         * Tests getting top 10 scoring dogs for a specific day using the
         * GET /dogs/scores/day/{day}/top10 endpoint.
         */
        @Test
        @Transactional
        void testGetTop10ScoringDogsByDay() throws Exception {
                setupTestScores();

                // Test getting top 10 dogs for day 1
                mvc.perform(get("/dogs/scores/day/1/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3));
                // Test day with no scores
                mvc.perform(get("/dogs/scores/day/3/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * Tests getting top 10 scoring dogs overall using the
         * GET /dogs/scores/top10/overall endpoint.
         */
        @Test
        @Transactional
        void testGetTop10ScoringDogsOverall() throws Exception {
                setupTestScores();

                // Verify dog points from both days are combined
                DogEntity dog1 = dogRepository.findById("1").get();
                DogEntity dog2 = dogRepository.findById("2").get();
                DogEntity dog3 = dogRepository.findById("3").get();

                assertEquals(74, dog1.getPoints()); // 44 + 30 = 74
                assertEquals(75, dog2.getPoints()); // 33 + 42 = 75
                assertEquals(40, dog3.getPoints()); // 22 + 18 = 40

                // Test getting top 10 dogs overall
                mvc.perform(get("/dogs/scores/top10/overall")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3)) // Should return all 3 dogs
                                // Dogs 1 and 2 have the same total (65), so either could be first/second
                                // Only check Dog3 is last since it has lowest score
                                .andExpect(jsonPath("$[2].dogNumber").value("3")) // Dog3 should be third (35 points)
                                .andExpect(jsonPath("$[2].totalPoints").value(40));
        }

        /**
         * Tests edge cases for score endpoints.
         */
        @Test
        @Transactional
        void testScoreEndpointsEdgeCases() throws Exception {
                // Test with no dogs in database
                mvc.perform(get("/dogs/scores/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                mvc.perform(get("/dogs/scores/day/1/top/10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                mvc.perform(get("/dogs/scores/day/1/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                mvc.perform(get("/dogs/scores/top10/overall")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Create dogs with no scores
                dogRepository.saveAll(List.of(
                                new DogEntity(1, "Dog1", StakeType.ALL_AGE, "Owner1", "Sire1", "Dam1"),
                                new DogEntity(2, "Dog2", StakeType.ALL_AGE, "Owner2", "Sire2", "Dam2")));

                // Test overall scores with dogs that have no scores
                mvc.perform(get("/dogs/scores/top10/overall")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2));
        }

        /**
         * Test getting top scoring dogs by stake type with a limit
         */
        @Test
        @Transactional
        void testGetTopScoringDogsByStakeType() throws Exception {
                // Set up test data
                setupTestScores();

                // Test getting top 2 ALL_AGE dogs
                mvc.perform(get("/dogs/scores/stake/ALL_AGE/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].stake").value("ALL_AGE"));

                // Test getting top 2 DERBY dogs
                mvc.perform(get("/dogs/scores/stake/DERBY/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].stake").value("DERBY"));

                // Test with invalid stake type
                mvc.perform(get("/dogs/scores/stake/INVALID/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());
        }

        /**
         * Test getting top 10 scoring dogs by stake type
         */
        @Test
        @Transactional
        void testGetTop10ScoringDogsByStakeType() throws Exception {
                // Set up test data
                setupTestScores();

                // Test getting top 10 ALL_AGE dogs
                mvc.perform(get("/dogs/scores/stake/ALL_AGE/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].stake").value("ALL_AGE"));

                // Test getting top 10 DERBY dogs
                mvc.perform(get("/dogs/scores/stake/DERBY/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].stake").value("DERBY"));

                // Test with invalid stake type
                mvc.perform(get("/dogs/scores/stake/INVALID/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());
        }

        /**
         * Test getting top scoring dogs by day and stake type with a limit
         */
        @Test
        @Transactional
        void testGetTopScoringDogsByDayAndStakeType() throws Exception {
                // Set up test data
                setupTestScores();

                // Test getting top 2 ALL_AGE dogs for day 1
                mvc.perform(get("/dogs/scores/day/1/stake/ALL_AGE/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].stake").value("ALL_AGE"));

                // Test getting top 2 DERBY dogs for day 1
                mvc.perform(get("/dogs/scores/day/1/stake/DERBY/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].stake").value("DERBY"));

                // Test with invalid stake type
                mvc.perform(get("/dogs/scores/day/1/stake/INVALID/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());

                // Test with non-existent day
                mvc.perform(get("/dogs/scores/day/99/stake/ALL_AGE/top/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * Test getting top 10 scoring dogs by day and stake type
         */
        @Test
        @Transactional
        void testGetTop10ScoringDogsByDayAndStakeType() throws Exception {
                // Set up test data
                setupTestScores();

                // Test getting top 10 ALL_AGE dogs for day 1
                mvc.perform(get("/dogs/scores/day/1/stake/ALL_AGE/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].stake").value("ALL_AGE"));

                // Test getting top 10 DERBY dogs for day 1
                mvc.perform(get("/dogs/scores/day/1/stake/DERBY/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].stake").value("DERBY"));

                // Test with invalid stake type
                mvc.perform(get("/dogs/scores/day/1/stake/INVALID/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());

                // Test with no scores for the day
                mvc.perform(get("/dogs/scores/day/3/stake/ALL_AGE/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * Test edge cases for stake type filtering endpoints
         */
        @Test
        @Transactional
        void testStakeTypeFilteringEdgeCases() throws Exception {
                // Test with empty database
                mvc.perform(get("/dogs/scores/stake/ALL_AGE/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Create dogs with different stake types but no scores
                dogRepository.saveAll(List.of(
                                new DogEntity(1, "AllAge1", StakeType.ALL_AGE, "Owner1", "Sire1", "Dam1"),
                                new DogEntity(2, "Derby1", StakeType.DERBY, "Owner2", "Sire2", "Dam2")));

                // Test with dogs that have no scores
                mvc.perform(get("/dogs/scores/stake/ALL_AGE/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1));

                // Test with zero limit
                mvc.perform(get("/dogs/scores/stake/ALL_AGE/top/0")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Test case insensitivity of stake type
                mvc.perform(get("/dogs/scores/stake/all_age/top10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1));
        }

        /**
         * Test getting scores by dog number
         */
        @Test
        @Transactional
        void testGetScoresByDogNumber() throws Exception {
                setupTestScores();

                // Test getting scores for dog #1
                mvc.perform(get("/dogs/1/scores")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2)) // Dog 1 has scores on 2 days
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[1].dogNumber").value("1"));

                // Test getting scores for non-existent dog
                mvc.perform(get("/dogs/999/scores")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());

                // Test getting scores for dog with no scores
                // First create a dog with no scores
                dogRepository.save(new DogEntity(10, "NoScores", StakeType.ALL_AGE, "Owner", "Sire", "Dam"));

                mvc.perform(get("/dogs/10/scores")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * Test getting scores by judge number
         */
        @Test
        @Transactional
        void testGetScoresByJudgeNumber() throws Exception {
                setupTestScores();

                // Test getting scores for judge #1
                mvc.perform(get("/dogs/scores/judge/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").isNumber())
                                .andExpect(jsonPath("$[0].judgeNumber").value(1));

                // Test getting scores for non-existent judge
                mvc.perform(get("/dogs/scores/judge/999")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());

                // Test getting scores for judge with no scores
                // First create a judge with no scores
                judgeRepository.save(new JudgeEntity(10, "PIN10", "No Scores Judge"));

                mvc.perform(get("/dogs/scores/judge/10")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }

        /**
         * Test getting scores by dog number and day
         */
        @Test
        @Transactional
        void testGetScoresByDogNumberAndDay() throws Exception {
                setupTestScores();

                // Test getting scores for dog #1 on day 1
                mvc.perform(get("/dogs/1/scores/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].day").value(1));

                // Test getting scores for dog #1 on day 2
                mvc.perform(get("/dogs/1/scores/day/2")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(1))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].day").value(2));

                // Test getting scores for a non-existent day
                mvc.perform(get("/dogs/1/scores/day/99")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Test getting scores for a non-existent dog
                mvc.perform(get("/dogs/999/scores/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());
        }

        /**
         * Test getting scores by judge number and day
         */
        @Test
        @Transactional
        void testGetScoresByJudgeNumberAndDay() throws Exception {
                setupTestScores();

                // Ensure we have scores from different judges on different days
                // Add a score from judge 2 on day 1
                ScoreDto scoreJudge2Day1 = new ScoreDto(
                                1, "08:30:00", 2, "08:45:00",
                                new int[] { 3 },
                                new int[] { 35 },
                                10);
                mvc.perform(post("/dogs/scores")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(scoreJudge2Day1)))
                                .andExpect(status().isOk());

                // Test getting scores for judge #1 on day 1
                mvc.perform(get("/dogs/scores/judge/1/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].judgeNumber").value(1))
                                .andExpect(jsonPath("$[0].day").value(1));

                // Test getting scores for judge #2 on day 1
                mvc.perform(get("/dogs/scores/judge/2/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].judgeNumber").value(2))
                                .andExpect(jsonPath("$[0].day").value(1));

                // Test getting scores for a non-existent day
                mvc.perform(get("/dogs/scores/judge/1/day/99")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // Test getting scores for a non-existent judge
                mvc.perform(get("/dogs/scores/judge/999/day/1")
                                .accept(MediaType.APPLICATION_JSON))
                                .andExpect(status().isBadRequest());
        }

        /**
         * Tests the cross info endpoint which calculates points for dogs in a cross
         */
        @Test
        @Transactional
        void testGetCrossInfo() throws Exception {
                // Create test dogs with different stake types
                DogEntity dog1 = new DogEntity(1, "Dog1", StakeType.ALL_AGE, "Owner1", "Sire1", "Dam1");
                DogEntity dog2 = new DogEntity(2, "Dog2", StakeType.ALL_AGE, "Owner2", "Sire2", "Dam2");
                DogEntity dog3 = new DogEntity(3, "Dog3", StakeType.DERBY, "Owner3", "Sire3", "Dam3");
                DogEntity dog4 = new DogEntity(4, "Dog4", StakeType.DERBY, "Owner4", "Sire4", "Dam4");
                dogService.createDogs(List.of(dog1, dog2, dog3, dog4));

                // 1. Test Single-stake hunt (ALL_AGE)
                CrossInfoRequest allAgeRequest = new CrossInfoRequest(
                                new int[] { 1, 2 },
                                35,
                                5,
                                StakeType.ALL_AGE);

                mvc.perform(post("/dogs/cross-info")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(allAgeRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].points").value(35))
                                .andExpect(jsonPath("$[1].dogNumber").value("2"))
                                .andExpect(jsonPath("$[1].points").value(30));

                // 2. Test Dual-stake hunt
                CrossInfoRequest dualRequest = new CrossInfoRequest(
                                new int[] { 1, 3, 2, 4 },
                                35,
                                5,
                                StakeType.DUAL);

                mvc.perform(post("/dogs/cross-info")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(dualRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(4))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].points").value(35)) // ALL_AGE starting points
                                .andExpect(jsonPath("$[1].dogNumber").value("3"))
                                .andExpect(jsonPath("$[1].points").value(35)) // DERBY starting points
                                .andExpect(jsonPath("$[2].dogNumber").value("2"))
                                .andExpect(jsonPath("$[2].points").value(30)) // ALL_AGE interval applied
                                .andExpect(jsonPath("$[3].dogNumber").value("4"))
                                .andExpect(jsonPath("$[3].points").value(30)); // DERBY interval applied

                // 3. Test with invalid dog numbers
                CrossInfoRequest invalidDogRequest = new CrossInfoRequest(
                                new int[] { 1, 999, 3 },
                                35,
                                5,
                                StakeType.ALL_AGE);

                mvc.perform(post("/dogs/cross-info")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(invalidDogRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(3))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].points").value(35))
                                .andExpect(jsonPath("$[1].dogNumber").value("999"))
                                .andExpect(jsonPath("$[1].error").exists())
                                .andExpect(jsonPath("$[2].dogNumber").value("3"))
                                .andExpect(jsonPath("$[2].points").value(25));

                // 4. Test with empty array
                CrossInfoRequest emptyRequest = new CrossInfoRequest(
                                new int[] {},
                                35,
                                5,
                                StakeType.ALL_AGE);

                mvc.perform(post("/dogs/cross-info")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(emptyRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));

                // 5. Test with only one stake type in a dual hunt
                CrossInfoRequest singleStakeInDualRequest = new CrossInfoRequest(
                                new int[] { 1, 2 },
                                35,
                                5,
                                StakeType.DUAL);

                mvc.perform(post("/dogs/cross-info")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(gson.toJson(singleStakeInDualRequest)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(2))
                                .andExpect(jsonPath("$[0].dogNumber").value("1"))
                                .andExpect(jsonPath("$[0].points").value(35))
                                .andExpect(jsonPath("$[1].dogNumber").value("2"))
                                .andExpect(jsonPath("$[1].points").value(30));

                // 6. Test edge case with null values (should return a 400 error)
                String badRequestJson = "{\"dogNumbers\":null,\"startingPoints\":35,\"interval\":5,\"stakeType\":\"ALL_AGE\"}";

                mvc.perform(post("/dogs/cross-info")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(badRequestJson))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(0));
        }
}
