/* The api for creating and retrieving posts of any type, and for monitoring their comments
 */

package com.indiedev.backend.controller;

import com.indiedev.backend.dto.ArtistDtos.PostUpdate;
import com.indiedev.backend.dto.ArtistDtos.PostView;
import com.indiedev.backend.dto.CommentResponse;
import com.indiedev.backend.dto.ManageCommentRequest;
import com.indiedev.backend.model.*;
import com.indiedev.backend.service.PostService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
@RestController
@RequestMapping("/api/posts")
public class PostController {

    public record CommentBody(String content) {
    }

    public record BlockRequest(Long userId, String reason) {
    }

    private final PostService postService;

    public PostController(PostService postService) {
        this.postService = postService;
    }

    @PostMapping
    public PostWrapper savePost(
            @RequestBody PostWrapper postWrapper,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.savePost(postWrapper, userId);
    }

    @PutMapping("/{postId}")
    public PostView updatePost(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
            @RequestBody PostUpdate update) {
        return postService.updatePost(postId, userId, update);
    }

    @DeleteMapping("/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePost(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        postService.deletePost(postId, userId);
    }

    // Get posts by criteria
    @GetMapping
    public List<Post> getAllPosts(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getAllPosts(userId);
    }

    @GetMapping(path = "/byuserid/{posterId}")
    public List<Post> getAllPostsByUser(
            @PathVariable Long posterId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getAllPostsByUser(posterId, userId);
    }

    // The posts shown on an artist's profile, with their files
    @GetMapping(path = "/artist/{artistId}")
    public List<PostView> getArtistFeed(
            @PathVariable Long artistId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getArtistFeed(artistId, userId);
    }

    @GetMapping(path = "/bypostid/{postId}")
    public Post getPostById(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getPostById(postId, userId);
    }

    // Get files by criteria
    @GetMapping(path = "/files")
    public List<PostFile> getAllFiles(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getAllFiles(userId);
    }

    @GetMapping(path = "/files/bypostid/{postId}")
    public List<PostFile> getFilesByPostId(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getFilesByPostId(postId, userId);
    }

    @GetMapping(path = "/files/byfileid/{fileId}")
    public PostFile getFileById(
            @PathVariable Long fileId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getFileById(fileId, userId);
    }

    // Get comments for a post
    @GetMapping("/{postId}/comments")
    public List<Comment> getComments(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
            @RequestParam(required = false, defaultValue = "false") boolean includeHidden) {
        return postService.getCommentsForPost(postId, userId, includeHidden);
    }

    // Add comment to artwork/post, as JSON {"content": "..."} or as plain text
    @PostMapping(path = "/{postId}/comments", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CommentResponse commentOnArtwork(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
            @RequestBody CommentBody body) {
        return addComment(postId, userId, body.content());
    }

    @PostMapping(path = "/{postId}/comments", consumes = MediaType.TEXT_PLAIN_VALUE)
    public CommentResponse commentOnArtworkAsText(
            @PathVariable Long postId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
            @RequestBody(required = false) String content) {
        return addComment(postId, userId, content);
    }

    private CommentResponse addComment(Long postId, Long userId, String content) {
        Comment comment = postService.addComment(postId, userId, content);

        CommentResponse res = new CommentResponse();
        res.setId(comment.getId());
        res.setPostId(postId);
        res.setFanId(comment.getAuthorId());
        res.setArtistId(postService.artistIdForPost(postId));
        res.setAuthorId(comment.getAuthorId());
        res.setAuthorName(comment.getAuthorName());
        res.setAuthorRole(comment.getAuthorRole());
        res.setContent(comment.getContent());
        res.setInteractionType("COMMENT");
        res.setWeight(3.0);
        res.setGenre(postService.genreOf(postId));
        res.setHidden(comment.isHidden());
        res.setVisibilityStatus(comment.getVisibilityStatus());
        res.setCreatedAt(comment.getCreatedAt());
        res.setTimestamp(comment.getCreatedAt());
        return res;
    }

    // Hide or unhide comment
    @PutMapping("/{postId}/comments/{commentId}")
    public Comment updateComment(@PathVariable Long postId, @PathVariable Long commentId,
                                 @RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId,
                                 @RequestBody CommentBody update) {
        return postService.updateOwnComment(postId, commentId, callerId, update.content());
    }

    @DeleteMapping("/{postId}/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteComment(@PathVariable Long postId, @PathVariable Long commentId,
                              @RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId) {
        postService.deleteOwnComment(postId, commentId, callerId);
    }

    @PutMapping(path = {"/{postId}/comments/{commentId}/hide", "/comments/{commentId}/hide"})
    public Comment hideComment(
            @PathVariable(required = false) Long postId,
            @PathVariable Long commentId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
            @RequestParam(required = false, defaultValue = "true") boolean hidden) {
        return postService.hideComment(postId, commentId, userId, hidden);
    }

    // Monitor / Manage comment (hide, report, and/or block user)
    @PostMapping("/{postId}/comments/{commentId}/manage")
    public Comment manageComment(
            @PathVariable Long postId,
            @PathVariable Long commentId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId,
            @RequestBody ManageCommentRequest request) {
        return postService.manageComment(postId, commentId, callerId, request);
    }

    // Blocked users management for artists
    @GetMapping("/artists/{artistId}/blocked-users")
    public List<BlockedUser> getBlockedUsers(
            @PathVariable Long artistId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return postService.getBlockedUsers(artistId, userId);
    }

    @PostMapping("/artists/{artistId}/blocked-users")
    public BlockedUser blockUser(
            @PathVariable Long artistId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId,
            @RequestBody BlockRequest request) {
        return postService.blockUser(artistId, callerId, request.userId(), request.reason());
    }

    @DeleteMapping("/artists/{artistId}/blocked-users/{userId}")
    public ResponseEntity<Void> unblockUser(
            @PathVariable Long artistId,
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId,
            @PathVariable Long userId) {
        postService.unblockUser(artistId, callerId, userId);
        return ResponseEntity.ok().build();
    }
}
