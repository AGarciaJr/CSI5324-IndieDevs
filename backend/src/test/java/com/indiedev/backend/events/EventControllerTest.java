package com.indiedev.backend.events;

import com.indiedev.backend.model.Event;
import com.indiedev.backend.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@org.springframework.transaction.annotation.Transactional
@AutoConfigureMockMvc
class EventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EventRepository eventRepository;

    private Event existingEvent;

    @BeforeEach
    void setUp() {
        eventRepository.deleteAll();

        Event event = new Event();
        event.setArtistId(1L); // Luna Park, owned by account 2
        event.setStatus(com.indiedev.backend.model.EventStatus.PUBLISHED);
        event.setCapacity(100);
        event.setEventType("Concert");
        event.setTitle("Spring Showcase");
        event.setDescription("Original Showcase description.");
        event.setEventDate(LocalDateTime.now().plusDays(7));
        event.setLocation("The Arena");
        event.setImageUrl("https://example.com/spring.png");
        event.setReviewedAcknowledgment(true);

        existingEvent = eventRepository.save(event);
    }

    @Test
    @DisplayName("PUT /api/events/{id} - Successfully updates event")
    void testUpdateEventEndpointSuccess() throws Exception {
        String jsonPayload = """
                {
                    "artistId": 1,
                    "eventType": "Concert & Festival",
                    "title": "Spring Showcase Revamped",
                    "description": "Updated description with full band lineup.",
                    "eventDate": "%s",
                    "location": "The Grand Arena",
                    "capacity": 150,
                    "imageUrl": "https://example.com/revamped.png",
                    "reviewedAcknowledgment": true
                }
                """.formatted(LocalDateTime.now().plusDays(9).withNano(0));

        mockMvc.perform(put("/api/events/" + existingEvent.getId())
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andDo(print())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Spring Showcase Revamped"))
                .andExpect(jsonPath("$.eventType").value("Concert & Festival"))
                .andExpect(jsonPath("$.reviewedAcknowledgment").value(true));
    }

    @Test
    @DisplayName("PUT /api/events/{id} - Rejects update without review acknowledgment")
    void testUpdateEventWithoutAcknowledgment() throws Exception {
        String jsonPayload = """
                {
                    "artistId": 1,
                    "eventType": "Concert & Festival",
                    "title": "Spring Showcase Revamped",
                    "description": "Updated description.",
                    "eventDate": "%s",
                    "location": "The Arena",
                    "capacity": 100,
                    "reviewedAcknowledgment": false
                }
                """.formatted(LocalDateTime.now().plusDays(9).withNano(0));

        mockMvc.perform(put("/api/events/" + existingEvent.getId())
                        .header("X-User-Id", 2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        org.hamcrest.Matchers.containsString("Artist must acknowledge they have reviewed the details")));
        assertEquals("Spring Showcase", eventRepository.findEventById(existingEvent.getId()).getTitle());
    }

    @Test
    @DisplayName("GET /api/events/artist/{artistId} - Retrieves events for artist profile")
    void testGetEventsByArtist() throws Exception {
        mockMvc.perform(get("/api/events/artist/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Spring Showcase"))
                .andExpect(jsonPath("$[0].artistId").value(1));
    }
}
