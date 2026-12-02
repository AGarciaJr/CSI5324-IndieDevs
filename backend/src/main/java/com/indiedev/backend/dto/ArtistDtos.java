/* Requests and views used by the artist workspace: profile edits and the artist's post feed. */

package com.indiedev.backend.dto;

import com.indiedev.backend.model.PostFile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ArtistDtos {

    private ArtistDtos() {
    }

    public record ArtistProfileUpdate(
            @NotBlank(message = "Artist name is required") @Size(max = 120) String name,
            @NotBlank(message = "Genre is required") @Size(max = 120) String genre,
            @NotBlank(message = "Location is required") @Size(max = 200) String location,
            @Size(max = 2000) String bio,
            @Size(max = 255) String tags) {
    }

    // A null setting keeps its current value
    public record PostUpdate(String postText, Boolean isPublic, Boolean commentsAllowed) {
    }

    public record PostView(Long id, Long posterId, Long artistId, String authorName, String text, boolean isPublic,
                           boolean commentsAllowed, LocalDateTime createdAt, List<PostFile> files) {
    }
}
