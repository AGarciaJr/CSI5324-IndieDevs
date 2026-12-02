/* The api for the Create Event (artists only) and Update Event use cases */

package com.indiedev.backend.controller;

import com.indiedev.backend.dto.CreateEventRequest;
import com.indiedev.backend.model.Event;
import com.indiedev.backend.service.EventService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Event createEvent(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
                             @Valid @RequestBody CreateEventRequest request) {
        return eventService.createEvent(userId, request);
    }

    // The signed-in artist's own events, including drafts
    @GetMapping(path = "/mine")
    public List<Event> getMyEvents(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return eventService.getEventsForArtist(userId);
    }

    @GetMapping
    public List<Event> getAllEvents(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return eventService.getAllEvents(userId);
    }

    @GetMapping("/{id}")
    public Event getEventById(@PathVariable Long id,
                              @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return eventService.getEventById(id, userId);
    }

    @GetMapping("/artist/{artistId}")
    public List<Event> getEventsByArtist(@PathVariable Long artistId,
                                         @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return eventService.getEventsByArtist(artistId, userId);
    }

    /**
     * Use Case: Update Event (Nicholas Nolen)
     */
    @PutMapping("/{id}")
    public Event updateEvent(@PathVariable Long id,
                             @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
                             @RequestBody Event updatedEvent) {
        return eventService.updateEvent(id, userId, updatedEvent);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteEvent(@PathVariable Long id,
                                            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        eventService.deleteEvent(id, userId);
        return ResponseEntity.noContent().build();
    }

    // Extensions 5a and 6a: tell the artist what to correct
    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ProblemDetail invalid(RuntimeException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail invalidFields(MethodArgumentNotValidException exception) {
        String message = exception.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(". "));
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, message);
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ProblemDetail missing(NoSuchElementException exception) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
    }
}
