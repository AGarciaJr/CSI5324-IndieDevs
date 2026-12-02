/* Artist use cases end to end at the api: profile, posts, monitoring comments, events, and messages.
 * Focuses on ownership: an artist manages their own content and nobody else's.
 */

package com.indiedev.backend.artist;

import com.indiedev.backend.model.*;
import com.indiedev.backend.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ArtistWorkspaceTest {

    private static final long FAN = 1L;
    private static final long LUNA = 2L;         // owns artist profile 1
    private static final long ADMIN = 3L;
    private static final long BRAZOS = 4L;       // owns artist profile 5
    private static final long SECOND_FAN = 5L;

    @Autowired private MockMvc mvc;
    @Autowired private PostRepository posts;
    @Autowired private CommentRepository comments;
    @Autowired private ReportRepository reports;
    @Autowired private EventRepository events;
    @Autowired private ArtistRepository artists;
    @Autowired private ArtistFollowRepository follows;
    @Autowired private NotificationRepository notifications;

    private Post post;

    @BeforeEach
    void setUp() {
        post = newPost(true);
    }

    private Post newPost(boolean isPublic) {
        Post p = new Post();
        p.setPosterId(LUNA);
        p.setPostText("Cabin sessions");
        p.setPublic(isPublic);
        p.setCommentsAllowed(true);
        return posts.save(p);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, Long as, String body) throws Exception {
        if (as != null) request.header("X-User-Id", as);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private long comment(long author, String text) throws Exception {
        send(post("/api/posts/" + post.getId() + "/comments"), author, "{\"content\": \"" + text + "\"}")
                .andExpect(status().isOk());
        var list = comments.findByPostIdOrderByCreatedAtAsc(post.getId());
        return list.get(list.size() - 1).getId();
    }

    // ------------------------------------------------------------ Profile

    @Test
    void artistLoadsAndEditsOnlyTheirOwnProfile() throws Exception {
        String body = """
                {"name": "Luna Park Trio", "genre": "Folk", "location": "Waco, TX", "bio": "New bio", "tags": "Folk"}""";
        send(get("/api/artists/me"), LUNA, null).andExpect(jsonPath("$.id").value(1));
        send(put("/api/artists/1"), LUNA, body).andExpect(status().isOk());
        assertThat(artists.findArtistById(1L).getName()).isEqualTo("Luna Park Trio");
        // Old coordinates must not be used for a new location
        assertThat(artists.findArtistById(1L).getLatitude()).isNull();

        send(put("/api/artists/1"), BRAZOS, body).andExpect(status().isForbidden());
        send(put("/api/artists/1"), FAN, body).andExpect(status().isForbidden());
        send(put("/api/artists/1"), null, body).andExpect(status().isUnauthorized());
        send(put("/api/artists/1"), LUNA, body.replace("Luna Park Trio", " ")).andExpect(status().isBadRequest());
        send(post("/api/artists"), FAN, "{\"id\": 1, \"name\": \"Hijacked\"}").andExpect(status().isForbidden());
    }

    @Test
    void suspendedProfileLosesArtistPermissions() throws Exception {
        Artist luna = artists.findArtistById(1L);
        luna.setSuspended(true);
        artists.save(luna);

        send(post("/api/posts"), LUNA, "{\"post\": {\"postText\": \"hi\"}}").andExpect(status().isForbidden());
        send(put("/api/posts/" + post.getId()), LUNA, "{\"postText\": \"hi\"}").andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------ Make a Post

    @Test
    void createdPostAppearsInTheArtistFeedNewestFirst() throws Exception {
        String longText = "a".repeat(4000);
        send(post("/api/posts"), LUNA, """
                {"post": {"postText": "%s", "isPublic": true, "commentsAllowed": false},
                 "files": [{"name": "cover.png", "type": "image/png", "content": "https://example.com/cover.png"}]}"""
                .formatted(longText)).andExpect(status().isOk());

        send(get("/api/posts/artist/1"), null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].text").value(longText))
                .andExpect(jsonPath("$[0].authorName").value("Luna Park"))
                .andExpect(jsonPath("$[0].isPublic").value(true))
                .andExpect(jsonPath("$[0].files[0].name").value("cover.png"))
                .andExpect(jsonPath("$[1].id").value(post.getId()));
    }

    @Test
    void creatingAPostNeedsASignedInArtistAndCannotOverwriteAnother() throws Exception {
        send(post("/api/posts"), null, "{\"post\": {\"posterId\": 2, \"postText\": \"spoof\"}}")
                .andExpect(status().isUnauthorized());
        send(post("/api/posts"), BRAZOS, "{\"post\": {\"id\": " + post.getId() + ", \"postText\": \"stolen\"}}")
                .andExpect(status().isOk());
        assertThat(posts.findPostById(post.getId()).getPostText()).isEqualTo("Cabin sessions");
    }

    @Test
    void unsafeOrOversizedPostContentIsRejected() throws Exception {
        String body = "{\"post\": {\"postText\": \"x\"}, \"files\": [{\"type\": \"%s\", \"content\": \"%s\"}]}";
        send(post("/api/posts"), LUNA, body.formatted("image/png", "javascript:alert(1)")).andExpect(status().isBadRequest());
        send(post("/api/posts"), LUNA, body.formatted("text/html", "https://example.com/a")).andExpect(status().isBadRequest());
        send(post("/api/posts"), LUNA, "{\"post\": {\"postText\": \"" + "a".repeat(5001) + "\"}}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void nonPublicPostsAreForTheArtistFollowersAndAdmins() throws Exception {
        String url = "/api/posts/bypostid/" + newPost(false).getId();
        send(get(url), null, null).andExpect(status().isNotFound());
        send(get(url), SECOND_FAN, null).andExpect(status().isNotFound());
        send(get(url), LUNA, null).andExpect(status().isOk());
        send(get(url), ADMIN, null).andExpect(status().isOk());

        ArtistFollow follow = new ArtistFollow();
        follow.setFanId(SECOND_FAN);
        follow.setArtistId(1L);
        follows.save(follow);
        send(get(url), SECOND_FAN, null).andExpect(status().isOk());
    }

    @Test
    void artistEditsAndRemovesOnlyTheirOwnPosts() throws Exception {
        String url = "/api/posts/" + post.getId();
        send(put(url), BRAZOS, "{\"postText\": \"nope\"}").andExpect(status().isForbidden());
        send(delete(url), BRAZOS, null).andExpect(status().isForbidden());
        send(delete(url), null, null).andExpect(status().isUnauthorized());

        send(put(url), LUNA, "{\"postText\": \"Edited\"}").andExpect(jsonPath("$.text").value("Edited"))
                .andExpect(jsonPath("$.isPublic").value(true));
        send(put(url), LUNA, "{\"postText\": \" \"}").andExpect(status().isBadRequest());

        send(delete(url), LUNA, null).andExpect(status().isNoContent());
        send(get("/api/posts/bypostid/" + post.getId()), LUNA, null).andExpect(status().isNotFound());
        assertThat(posts.findPostById(post.getId())).isNotNull();
    }

    // ------------------------------------------------------------ Monitor Comments

    @Test
    void commentAuthorIsTheSignedInAccountAndQuotesSurvive() throws Exception {
        long id = comment(FAN, "She said \\\"wow\\\" twice");
        Comment saved = comments.findById(id).orElseThrow();
        assertThat(saved.getContent()).isEqualTo("She said \"wow\" twice");
        assertThat(saved.getAuthorId()).isEqualTo(FAN);
        send(post("/api/posts/" + post.getId() + "/comments?fanId=1"), null, "{\"content\": \"spoof\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void onlyThePostsArtistOrAnAdminCanHideAndSeeHiddenComments() throws Exception {
        String hide = "/api/posts/" + post.getId() + "/comments/" + comment(FAN, "spam") + "/hide";
        send(put(hide), BRAZOS, null).andExpect(status().isForbidden());
        send(put(hide), SECOND_FAN, null).andExpect(status().isForbidden());
        send(put(hide), null, null).andExpect(status().isUnauthorized());
        send(put(hide), LUNA, null).andExpect(jsonPath("$.hidden").value(true));

        String list = "/api/posts/" + post.getId() + "/comments?includeHidden=true";
        send(get(list), FAN, null).andExpect(jsonPath("$.length()").value(0));
        send(get(list), BRAZOS, null).andExpect(jsonPath("$.length()").value(0));
        send(get(list), LUNA, null).andExpect(jsonPath("$.length()").value(1));
        send(get(list), ADMIN, null).andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void reportingACommentHidesItAndReportsTheCommenterNotTheArtistsPost() throws Exception {
        long id = comment(SECOND_FAN, "abuse");
        String url = "/api/posts/" + post.getId() + "/comments/" + id + "/manage";
        send(post(url), BRAZOS, "{\"report\": true}").andExpect(status().isForbidden());
        send(post(url), LUNA, "{\"report\": true, \"reportReason\": \"Harassment\"}")
                .andExpect(jsonPath("$.hidden").value(true));

        Report report = reports.findByReporterIdOrderByCreatedAtDesc(LUNA).get(0);
        assertThat(report.getTargetType()).isEqualTo(ReportTargetType.USER);
        assertThat(report.getReportedUserId()).isEqualTo(SECOND_FAN);
        assertThat(report.getTargetSnapshot()).contains("abuse");
    }

    @Test
    void blockingStopsCommentsAndMessagesUntilUnblocked() throws Exception {
        String base = "/api/posts/artists/1/blocked-users";
        send(post(base), BRAZOS, "{\"userId\": 5}").andExpect(status().isForbidden());
        send(post(base), LUNA, "{\"userId\": 2}").andExpect(status().isBadRequest());
        send(post(base), LUNA, "{\"userId\": 5}").andExpect(status().isOk());
        send(get(base), BRAZOS, null).andExpect(status().isForbidden());

        String message = "{\"recipientId\": 2, \"messageText\": \"hello\"}";
        // Leaving out or changing the artist id in the request cannot get around the block
        send(post("/api/posts/" + post.getId() + "/comments?artistId=5"), SECOND_FAN, "{\"content\": \"hi\"}")
                .andExpect(status().isForbidden());
        send(post("/api/conversations/send"), SECOND_FAN, message).andExpect(status().isForbidden());

        send(delete(base + "/5"), BRAZOS, null).andExpect(status().isForbidden());
        send(delete(base + "/5"), LUNA, null).andExpect(status().isOk());
        send(post("/api/conversations/send"), SECOND_FAN, message).andExpect(status().isOk());
    }

    // ------------------------------------------------------------ Create / Update Event

    private Event event(EventStatus status) {
        Event e = new Event();
        e.setArtistId(1L);
        e.setTitle("Show");
        e.setDescription("A show");
        e.setStartsAt(LocalDateTime.now().plusDays(5).withNano(0));
        e.setLocation("Austin");
        e.setCapacity(50);
        e.setStatus(status);
        e.setTicketTiers(java.util.List.of(new TicketTier("GA", new java.math.BigDecimal("10.00"))));
        return events.save(e);
    }

    private String update(Event e, String status, String price) {
        return """
                {"eventType": "Concert", "title": "New title", "description": "d", "eventDate": "%s",
                 "location": "Waco", "capacity": 60, "status": "%s", "reviewedAcknowledgment": true,
                 "ticketTiers": [{"name": "GA", "price": %s}]}""".formatted(e.getStartsAt(), status, price);
    }

    @Test
    void createdEventKeepsItsTypeAndFlyer() throws Exception {
        send(post("/api/events"), LUNA, """
                {"title": "Expo", "description": "d", "startsAt": "%s", "location": "Waco", "virtual": false,
                 "capacity": 10, "ticketTiers": [{"name": "GA", "price": 0}], "saveAsDraft": true,
                 "eventType": "Exhibition", "imageUrl": "https://example.com/f.png"}"""
                .formatted(LocalDateTime.now().plusDays(3).withNano(0)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.eventType").value("Exhibition"))
                .andExpect(jsonPath("$.imageUrl").value("https://example.com/f.png"));
    }

    @Test
    void onlyTheOwnerCanUpdateOrDeleteAnEvent() throws Exception {
        Event e = event(EventStatus.PUBLISHED);
        String url = "/api/events/" + e.getId();
        send(put(url), BRAZOS, update(e, "PUBLISHED", "10")).andExpect(status().isForbidden());
        send(put(url), FAN, update(e, "PUBLISHED", "10")).andExpect(status().isForbidden());
        send(put(url), null, update(e, "PUBLISHED", "10")).andExpect(status().isUnauthorized());
        send(delete(url), BRAZOS, null).andExpect(status().isForbidden());
        send(put(url), LUNA, update(e, "PUBLISHED", "10")).andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
        send(put("/api/events/999999"), LUNA, update(e, "DRAFT", "10")).andExpect(status().isNotFound());
    }

    @Test
    void artistsCannotPublishAroundAdminReview() throws Exception {
        Event draft = event(EventStatus.DRAFT);
        send(put("/api/events/" + draft.getId()), LUNA, update(draft, "PUBLISHED", "10"))
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));
        Event published = event(EventStatus.PUBLISHED);
        send(put("/api/events/" + published.getId()), LUNA, update(published, "PUBLISHED", "99"))
                .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));
        Event removed = event(EventStatus.REMOVED);
        send(put("/api/events/" + removed.getId()), LUNA, update(removed, "PUBLISHED", "10"))
                .andExpect(status().isConflict());
    }

    @Test
    void draftsAreVisibleOnlyToTheirOwnerAndAdmins() throws Exception {
        events.deleteAll();
        Event draft = event(EventStatus.DRAFT);
        for (Long viewer : new Long[] {null, FAN, BRAZOS}) {
            send(get("/api/events/" + draft.getId()), viewer, null).andExpect(status().isNotFound());
            send(get("/api/events/artist/1"), viewer, null).andExpect(jsonPath("$.length()").value(0));
            send(get("/api/events"), viewer, null).andExpect(jsonPath("$.length()").value(0));
        }
        send(get("/api/events/artist/1"), LUNA, null).andExpect(jsonPath("$.length()").value(1));
        send(get("/api/events/" + draft.getId()), ADMIN, null).andExpect(status().isOk());
    }

    // ------------------------------------------------------------ Message Users

    @Test
    void messagesReachTheAccountAndNotifyIt() throws Exception {
        send(post("/api/conversations/send"), LUNA, "{\"recipientId\": 5, \"messageText\": \"Thanks!\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.senderId").value(LUNA))
                .andExpect(jsonPath("$.recipientName").value("Second Fan"));
        assertThat(notifications.findByRecipientIdOrderByCreatedAtDesc(SECOND_FAN)).isNotEmpty();
    }

    @Test
    void invalidMessagesAndOtherPeoplesConversationsAreRefused() throws Exception {
        String url = "/api/conversations/send";
        send(post(url), LUNA, "{\"recipientId\": 5, \"messageText\": \" \"}").andExpect(status().isBadRequest());
        send(post(url), LUNA, "{\"recipientId\": 5, \"messageText\": \"i will kill you\"}").andExpect(status().isBadRequest());
        send(post(url), LUNA, "{\"recipientId\": 2, \"messageText\": \"me\"}").andExpect(status().isBadRequest());
        send(post(url), LUNA, "{\"recipientName\": \"Nobody Here\", \"messageText\": \"hi\"}").andExpect(status().isNotFound());
        send(post(url), null, "{\"senderId\": 2, \"recipientId\": 5, \"messageText\": \"spoof\"}")
                .andExpect(status().isUnauthorized());

        send(get("/api/conversations/1/messages"), BRAZOS, null).andExpect(status().isForbidden());
        send(get("/api/conversations/user/2"), BRAZOS, null).andExpect(status().isForbidden());
        send(get("/api/conversations/user/2"), null, null).andExpect(status().isUnauthorized());
        send(get("/api/conversations"), LUNA, null).andExpect(status().isForbidden());
    }
}
