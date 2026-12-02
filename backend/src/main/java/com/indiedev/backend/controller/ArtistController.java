/* The api for creating, retrieving, and searching artists */

package com.indiedev.backend.controller;

import com.indiedev.backend.dto.ArtistDtos.ArtistProfileUpdate;
import com.indiedev.backend.dto.ArtistSearchCriteria;
import com.indiedev.backend.dto.ArtistSearchResult;
import com.indiedev.backend.model.Artist;
import com.indiedev.backend.service.ArtistService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
@RestController
@RequestMapping("/api/artists")
public class ArtistController {

    private final ArtistService artistService;

    public ArtistController(ArtistService artistService) {
        this.artistService = artistService;
    }

    // Profiles are provisioned by admins; artists edit their own with the PUT below
    @PostMapping
    public Artist saveArtist(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
                             @RequestBody Artist artist) {
        return artistService.saveArtist(userId, artist);
    }

    // The signed-in artist's own profile
    @GetMapping(path = "/me")
    public Artist getMyProfile(@RequestHeader(name = CurrentUser.HEADER, required = false) Long userId) {
        return artistService.getOwnProfile(userId);
    }

    @PutMapping(path = "/{artistId}")
    public Artist updateProfile(@PathVariable Long artistId,
                                @RequestHeader(name = CurrentUser.HEADER, required = false) Long userId,
                                @Valid @RequestBody ArtistProfileUpdate update) {
        return artistService.updateProfile(userId, artistId, update);
    }

    @GetMapping
    public List<Artist> getAllArtists(
            @RequestParam(required = false, defaultValue = "false") boolean includeSuspended) {
        return artistService.getAllArtists(includeSuspended);
    }

    @GetMapping(path = "/{artistId}")
    public Artist getArtistById(@PathVariable Long artistId) {
        return artistService.getArtistById(artistId);
    }

    // Search for Artist (fans only). Add radiusKm for a nearby search around lat/lng,
    // or around the fan's saved home location when lat/lng are left out.
    @GetMapping(path = "/search")
    public List<ArtistSearchResult> searchArtists(
            @RequestHeader(name = CurrentUser.HEADER, required = false) Long fanId,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false, defaultValue = "false") boolean includeSuspended) {
        return artistService.searchArtists(fanId,
                new ArtistSearchCriteria(name, genre, location, lat, lng, radiusKm), includeSuspended);
    }
}
