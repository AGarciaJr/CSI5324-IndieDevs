/* Handles the Make a Post and Monitor Comments use cases (artists), and commenting on posts.
 * Who is acting always comes from the signed-in account id, never from ids sent in the request body.
 */

package com.indiedev.backend.service;

import com.indiedev.backend.dto.ArtistDtos.PostUpdate;
import com.indiedev.backend.dto.ArtistDtos.PostView;
import com.indiedev.backend.dto.ManageCommentRequest;
import com.indiedev.backend.model.*;
import com.indiedev.backend.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional
public class PostService {

    static final int MAX_TEXT = 5000;
    static final int MAX_COMMENT = 2000;
    static final int MAX_FILES = 10;
    // About 10 MB of media once base64 encoded
    static final int MAX_FILE_CHARS = 14_000_000;

    private final PostRepository postRepository;
    private final FileRepository fileRepository;
    private final UserInteractionRepository interactionRepository;
    private final CommentRepository commentRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final ReportRepository reportRepository;
    private final UserAccountRepository userAccountRepository;
    private final ArtistRepository artistRepository;
    private final ArtistFollowRepository followRepository;
    private final AccessControlService accessControlService;

    public PostService(
            PostRepository postRepository,
            FileRepository fileRepository,
            UserInteractionRepository interactionRepository,
            CommentRepository commentRepository,
            BlockedUserRepository blockedUserRepository,
            ReportRepository reportRepository,
            UserAccountRepository userAccountRepository,
            ArtistRepository artistRepository,
            ArtistFollowRepository followRepository,
            AccessControlService accessControlService) {
        this.postRepository = postRepository;
        this.fileRepository = fileRepository;
        this.interactionRepository = interactionRepository;
        this.commentRepository = commentRepository;
        this.blockedUserRepository = blockedUserRepository;
        this.reportRepository = reportRepository;
        this.userAccountRepository = userAccountRepository;
        this.artistRepository = artistRepository;
        this.followRepository = followRepository;
        this.accessControlService = accessControlService;
    }

    private static ResponseStatusException fail(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    // ---------------------------------------------------------------- Make a Post

    // Save a Post and its PostFiles (stored together in a wrapper)
    public PostWrapper savePost(PostWrapper postWrapper, Long callerUserId) {
        UserAccount artist = accessControlService.requireArtist(callerUserId);
        if (postWrapper == null || postWrapper.getPost() == null) {
            throw fail(HttpStatus.BAD_REQUEST, "Post content is required");
        }
        Post submitted = postWrapper.getPost();
        List<PostFile> files = postWrapper.getFiles() == null ? List.of() : postWrapper.getFiles();

        // Extension 4a: Validate content presence
        String text = submitted.getPostText() == null ? "" : submitted.getPostText().trim();
        if (text.isEmpty() && files.isEmpty()) {
            throw fail(HttpStatus.BAD_REQUEST, "Post content (text or files) is required");
        }
        checkText(text);
        checkFiles(files);

        // Copy only what the artist may choose, so a request cannot overwrite another post by sending its id
        Post post = new Post();
        post.setPosterId(artist.getId());
        post.setPostText(text);
        post.setPublic(submitted.isPublic());
        post.setCommentsAllowed(submitted.isCommentsAllowed());
        post = postRepository.save(post);

        List<PostFile> savedFiles = new ArrayList<>();
        for (PostFile file : files) {
            PostFile copy = new PostFile();
            copy.setPostId(post.getId());
            copy.setName(file.getName());
            copy.setType(file.getType());
            copy.setContent(file.getContent());
            savedFiles.add(fileRepository.save(copy));
        }

        PostWrapper confirmation = new PostWrapper();
        confirmation.setPost(post);
        confirmation.setFiles(savedFiles);
        return confirmation;
    }

    public PostView updatePost(Long postId, Long callerId, PostUpdate update) {
        Post post = ownPost(postId, callerId);
        if (update.postText() != null) {
            String text = update.postText().trim();
            if (text.isEmpty() && fileRepository.findByPostId(postId).isEmpty()) {
                throw fail(HttpStatus.BAD_REQUEST, "Post content (text or files) is required");
            }
            checkText(text);
            post.setPostText(text);
        }
        if (update.isPublic() != null) {
            post.setPublic(update.isPublic());
        }
        if (update.commentsAllowed() != null) {
            post.setCommentsAllowed(update.commentsAllowed());
        }
        return view(postRepository.save(post));
    }

    // Removed posts stay in the database so reports and comments about them can still be reviewed
    public void deletePost(Long postId, Long callerId) {
        Post post = ownPost(postId, callerId);
        post.setHidden(true);
        postRepository.save(post);
    }

    private void checkText(String text) {
        if (text.length() > MAX_TEXT) {
            throw fail(HttpStatus.BAD_REQUEST, "Posts can be at most " + MAX_TEXT + " characters");
        }
    }

    private void checkFiles(List<PostFile> files) {
        if (files.size() > MAX_FILES) {
            throw fail(HttpStatus.BAD_REQUEST, "Attach at most " + MAX_FILES + " files");
        }
        for (PostFile file : files) {
            String type = file.getType() == null ? "" : file.getType();
            String content = file.getContent() == null ? "" : file.getContent();
            if (!type.matches("(image|audio|video)/[\\w.+-]{1,60}")) {
                throw fail(HttpStatus.BAD_REQUEST, "Only image, audio, and video files can be attached");
            }
            if (content.length() > MAX_FILE_CHARS) {
                throw fail(HttpStatus.BAD_REQUEST, "Each file can be at most 10 MB");
            }
            if (!content.matches("(?is)^(https?://\\S+|data:(image|audio|video)/.*)$")) {
                throw fail(HttpStatus.BAD_REQUEST, "Files must be uploads or http(s) links");
            }
            if (file.getName() != null && file.getName().length() > 255) {
                file.setName(file.getName().substring(0, 255));
            }
        }
    }

    // ---------------------------------------------------------------- Viewing posts

    public List<Post> getAllPosts(Long viewerId) {
        return postRepository.findAll().stream().filter(p -> canView(p, viewerId)).toList();
    }

    public List<Post> getAllPostsByUser(Long posterId, Long viewerId) {
        return postRepository.findByPosterId(posterId).stream().filter(p -> canView(p, viewerId)).toList();
    }

    // The feed on an artist's profile, newest first
    public List<PostView> getArtistFeed(Long artistId, Long viewerId) {
        return userAccountRepository.findByArtistId(artistId).stream()
                .flatMap(account -> postRepository.findByPosterId(account.getId()).stream())
                .filter(post -> canView(post, viewerId))
                .sorted(Comparator.comparing(Post::getPostDate, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(Post::getId).reversed())
                .map(this::view)
                .toList();
    }

    public Post getPostById(Long postId, Long viewerId) {
        Post post = postRepository.findPostById(postId);
        if (post == null || !canView(post, viewerId)) {
            throw fail(HttpStatus.NOT_FOUND, "Post not found with ID " + postId);
        }
        return post;
    }

    public List<PostFile> getAllFiles(Long viewerId) {
        return getAllPosts(viewerId).stream().flatMap(p -> fileRepository.findByPostId(p.getId()).stream()).toList();
    }

    public List<PostFile> getFilesByPostId(Long postId, Long viewerId) {
        getPostById(postId, viewerId);
        return fileRepository.findByPostId(postId);
    }

    public PostFile getFileById(Long fileId, Long viewerId) {
        PostFile file = fileRepository.findFileById(fileId);
        if (file == null) {
            throw fail(HttpStatus.NOT_FOUND, "File not found");
        }
        getPostById(file.getPostId(), viewerId);
        return file;
    }

    // Public posts are for everyone. Others are for the artist, their followers, and admins.
    private boolean canView(Post post, Long viewerId) {
        UserAccount viewer = accessControlService.viewer(viewerId).orElse(null);
        if (viewer != null && viewer.getRole() == Role.ADMIN) {
            return true;
        }
        if (post.isHidden()) {
            return false;
        }
        if (post.isPublic()) {
            return true;
        }
        if (viewer == null) {
            return false;
        }
        Long artistId = artistIdOf(post);
        return viewer.getId().equals(post.getPosterId())
                || (artistId != null && followRepository.existsByFanIdAndArtistId(viewer.getId(), artistId));
    }

    private PostView view(Post post) {
        UserAccount poster = post.getPosterId() == null ? null
                : userAccountRepository.findById(post.getPosterId()).orElse(null);
        Artist artist = poster == null || poster.getArtistId() == null ? null
                : artistRepository.findById(poster.getArtistId()).orElse(null);
        String author = artist != null ? artist.getName() : poster != null ? poster.getDisplayName() : "Artist";
        return new PostView(post.getId(), post.getPosterId(), artist == null ? null : artist.getId(), author,
                post.getPostText(), post.isPublic(), post.isCommentsAllowed(), post.getPostDate(),
                fileRepository.findByPostId(post.getId()));
    }

    private Long artistIdOf(Post post) {
        return post.getPosterId() == null ? null
                : userAccountRepository.findById(post.getPosterId()).map(UserAccount::getArtistId).orElse(null);
    }

    private Post ownPost(Long postId, Long callerId) {
        UserAccount artist = accessControlService.requireArtist(callerId);
        Post post = getPostById(postId, callerId);
        if (!artist.getId().equals(post.getPosterId())) {
            throw fail(HttpStatus.FORBIDDEN, "You can only manage your own posts");
        }
        return post;
    }

    // ---------------------------------------------------------------- Comments

    public Comment addComment(Long postId, Long callerId, String content) {
        UserAccount author = accessControlService.requireAnyRole(callerId, Role.FAN, Role.ARTIST);
        if (content == null || content.trim().isEmpty()) {
            throw fail(HttpStatus.BAD_REQUEST, "Comment content cannot be empty");
        }
        if (content.trim().length() > MAX_COMMENT) {
            throw fail(HttpStatus.BAD_REQUEST, "Comments can be at most " + MAX_COMMENT + " characters");
        }
        Post post = getPostById(postId, callerId);
        if (!post.isCommentsAllowed()) {
            throw fail(HttpStatus.BAD_REQUEST, "Comments are disabled for this post");
        }
        Long artistId = artistIdOf(post);
        if (artistId != null && blockedUserRepository.existsByArtistIdAndBlockedUserId(artistId, author.getId())) {
            throw fail(HttpStatus.FORBIDDEN, "User is blocked from commenting on this artist's posts");
        }

        // 1. Persist JPA Comment entity
        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setAuthorId(author.getId());
        comment.setAuthorName(author.getDisplayName() != null ? author.getDisplayName() : author.getUsername());
        comment.setAuthorRole(author.getRole() == Role.ARTIST ? "Artist" : "Fan");
        comment.setContent(content.trim());
        comment.setVisibilityStatus("VISIBLE");
        comment.setHidden(false);
        comment.setCreatedAt(LocalDateTime.now());
        Comment savedComment = commentRepository.save(comment);

        // 2. Persist UserInteraction for algorithmic recommendation weighting (weight = 3.0).
        // An artist replying on their own post says nothing about their taste.
        if (artistId != null && !author.getId().equals(post.getPosterId())) {
            UserInteraction interaction = new UserInteraction();
            interaction.setPostId(postId);
            interaction.setFanId(author.getId());
            interaction.setArtistId(artistId);
            interaction.setInteractionType("COMMENT");
            interaction.setGenre(genreOf(postId));
            interaction.setContent(content.trim());
            interactionRepository.save(interaction);
        }

        return savedComment;
    }

    public Long artistIdForPost(Long postId) {
        Post post = postRepository.findPostById(postId);
        return post == null ? null : artistIdOf(post);
    }

    public String genreOf(Long postId) {
        Long artistId = artistIdForPost(postId);
        String genre = artistId == null ? null
                : artistRepository.findById(artistId).map(Artist::getGenre).orElse(null);
        return genre == null || genre.isBlank() ? "General" : genre;
    }

    // Hidden comments are only returned to the post's artist and to admins
    public List<Comment> getCommentsForPost(Long postId, Long viewerId, boolean includeHidden) {
        Post post = getPostById(postId, viewerId);
        if (includeHidden && canModerate(post, viewerId)) {
            return commentRepository.findByPostIdOrderByCreatedAtAsc(postId).stream()
                    .filter(comment -> !"DELETED".equals(comment.getVisibilityStatus())).toList();
        }
        return commentRepository.findByPostIdAndHiddenFalseOrderByCreatedAtAsc(postId);
    }

    public Comment updateOwnComment(Long postId, Long commentId, Long callerId, String content) {
        Comment comment = ownComment(postId, commentId, callerId);
        if (content == null || content.isBlank() || content.strip().length() > MAX_COMMENT) {
            throw fail(HttpStatus.BAD_REQUEST, "Enter a comment between 1 and " + MAX_COMMENT + " characters");
        }
        comment.setContent(content.strip());
        return commentRepository.save(comment);
    }

    public void deleteOwnComment(Long postId, Long commentId, Long callerId) {
        Comment comment = ownComment(postId, commentId, callerId);
        comment.setHidden(true);
        comment.setVisibilityStatus("DELETED");
        commentRepository.save(comment);
    }

    private Comment ownComment(Long postId, Long commentId, Long callerId) {
        accessControlService.requireAnyRole(callerId, Role.FAN, Role.ARTIST);
        Comment comment = comment(postId, commentId);
        if (!callerId.equals(comment.getAuthorId())) {
            throw fail(HttpStatus.FORBIDDEN, "You can only edit or delete your own comments");
        }
        return comment;
    }

    private boolean canModerate(Post post, Long viewerId) {
        return accessControlService.viewer(viewerId)
                .filter(v -> v.getRole() == Role.ADMIN || v.getId().equals(post.getPosterId()))
                .isPresent();
    }

    // ---------------------------------------------------------------- Monitor Comments

    public Comment hideComment(Long postId, Long commentId, Long callerId, boolean hidden) {
        Comment comment = comment(postId, commentId);
        UserAccount caller = accessControlService.requireAnyRole(callerId, Role.ARTIST, Role.ADMIN);
        if (caller.getRole() == Role.ARTIST) {
            ownPost(comment.getPostId(), callerId);
        }
        return setHidden(comment, hidden);
    }

    // The artist hides the comment and may also report it and block its author
    public Comment manageComment(Long postId, Long commentId, Long callerId, ManageCommentRequest request) {
        Comment comment = comment(postId, commentId);
        UserAccount artist = accessControlService.requireArtist(callerId);
        ownPost(comment.getPostId(), callerId);

        boolean ownComment = artist.getId().equals(comment.getAuthorId());
        if (ownComment && (request.isReport() || request.isBlockUser())) {
            throw fail(HttpStatus.BAD_REQUEST, "You cannot report or block yourself");
        }
        if (comment.getAuthorId() == null && (request.isReport() || request.isBlockUser())) {
            throw fail(HttpStatus.BAD_REQUEST, "This comment has no identified author");
        }

        // Main flow step 4: managing a comment always hides it when it is reported or its author is blocked
        if (request.isHide() || request.isReport() || request.isBlockUser()) {
            comment = setHidden(comment, true);
        }

        if (request.isBlockUser()) {
            block(artist.getArtistId(), comment.getAuthorId(), comment.getAuthorName(),
                    request.getBlockReason() != null ? request.getBlockReason() : "Abusive comments");
        }

        if (request.isReport()) {
            // Reported as the commenter's account: the post belongs to the artist filing the report
            Report report = new Report();
            report.setReporterId(artist.getId());
            report.setTargetType(ReportTargetType.USER);
            report.setTargetId(comment.getAuthorId());
            report.setReportedUserId(comment.getAuthorId());
            report.setReason(request.getReportReason() != null && !request.getReportReason().isBlank()
                    ? request.getReportReason() : "Inappropriate comment");
            report.setDetails(comment.getContent());
            report.setTargetSnapshot("Comment #" + comment.getId() + " on post #" + comment.getPostId()
                    + ": \"" + comment.getContent() + "\" by " + comment.getAuthorName());
            report.setStatus(ReportStatus.PENDING);
            reportRepository.save(report);
        }

        return comment;
    }

    private Comment comment(Long postId, Long commentId) {
        return commentRepository.findById(commentId)
                .filter(c -> postId == null || c.getPostId().equals(postId))
                .filter(c -> !"DELETED".equals(c.getVisibilityStatus()))
                .orElseThrow(() -> fail(HttpStatus.NOT_FOUND, "Comment not found"));
    }

    private Comment setHidden(Comment comment, boolean hidden) {
        comment.setHidden(hidden);
        comment.setVisibilityStatus(hidden ? "HIDDEN" : "VISIBLE");
        return commentRepository.save(comment);
    }

    // ---------------------------------------------------------------- Blocked users (keyed by artist profile id)

    public List<BlockedUser> getBlockedUsers(Long artistId, Long callerId) {
        accessControlService.requireArtistOwner(callerId, artistId);
        return blockedUserRepository.findByArtistIdOrderByBlockedAtDesc(artistId);
    }

    public BlockedUser blockUser(Long artistId, Long callerId, Long userId, String reason) {
        UserAccount artist = accessControlService.requireArtistOwner(callerId, artistId);
        UserAccount target = userId == null ? null : userAccountRepository.findById(userId).orElse(null);
        if (target == null) {
            throw fail(HttpStatus.NOT_FOUND, "Account not found");
        }
        if (target.getId().equals(artist.getId()) || target.getRole() == Role.ADMIN) {
            throw fail(HttpStatus.BAD_REQUEST, "This account cannot be blocked");
        }
        return block(artistId, target.getId(), target.getDisplayName(), reason != null ? reason : "Artist block");
    }

    public void unblockUser(Long artistId, Long callerId, Long userId) {
        accessControlService.requireArtistOwner(callerId, artistId);
        blockedUserRepository.deleteByArtistIdAndBlockedUserId(artistId, userId);
    }

    private BlockedUser block(Long artistId, Long userId, String userName, String reason) {
        return blockedUserRepository.findByArtistIdOrderByBlockedAtDesc(artistId).stream()
                .filter(b -> b.getBlockedUserId().equals(userId))
                .findFirst()
                .orElseGet(() -> {
                    BlockedUser blockedUser = new BlockedUser();
                    blockedUser.setArtistId(artistId);
                    blockedUser.setBlockedUserId(userId);
                    blockedUser.setBlockedUserName(userName);
                    blockedUser.setReason(reason);
                    blockedUser.setBlockedAt(LocalDateTime.now());
                    return blockedUserRepository.save(blockedUser);
                });
    }
}
