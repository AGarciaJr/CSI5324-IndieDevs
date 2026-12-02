package com.indiedev.backend.controller;

import com.indiedev.backend.model.*;
import com.indiedev.backend.repository.*;
import com.indiedev.backend.service.AccessControlService;
import com.indiedev.backend.service.AccountPasswords;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
public class AuthController {
    public static final String SESSION_ACCOUNT = "accountId";
    private final UserAccountRepository accounts;
    private final FanProfileRepository profiles;
    private final ArtistRepository artists;
    private final ArtistApplicationRepository applications;
    private final AccessControlService access;

    public AuthController(UserAccountRepository accounts, FanProfileRepository profiles,
                          ArtistRepository artists, ArtistApplicationRepository applications,
                          AccessControlService access) {
        this.accounts = accounts;
        this.profiles = profiles;
        this.artists = artists;
        this.applications = applications;
        this.access = access;
    }

    @PostMapping("/login")
    public Persona login(@Valid @RequestBody Login input, HttpServletRequest request) {
        UserAccount account = accounts.findByUsernameIgnoreCase(input.username().strip())
                .filter(user -> AccountPasswords.matches(input.password(), user.getPasswordHash()))
                .filter(user -> user.getRole() == input.role())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials for this role"));
        if (!account.isActive()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is restricted");
        logout(request);
        request.getSession().setAttribute(SESSION_ACCOUNT, account.getId());
        return persona(account);
    }

    @GetMapping("/me")
    public Persona me(@RequestHeader(name = CurrentUser.HEADER, required = false) Long id) {
        return persona(access.requireAnyRole(id, Role.values()));
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session != null) session.invalidate();
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Persona register(@Valid @RequestBody Registration input,
                            @RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId) {
        Role role = input.role();
        if (role == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an account type");
        if (role == Role.ADMIN) access.requireRole(callerId, Role.ADMIN);
        String username = input.email().strip().toLowerCase(Locale.ROOT);
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setDisplayName(input.name().strip());
        account.setRole(role);
        account.setPasswordHash(AccountPasswords.hash(input.password()));

        if (role == Role.ARTIST) {
            if (input.genre() == null || input.genre().isBlank() || input.portfolioLinks() == null
                    || input.portfolioLinks().isBlank() || input.bio() == null || input.bio().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide a genre, portfolio links, and application statement");
            }
            Artist artist = new Artist(account.getDisplayName(), input.genre().strip(), input.location(),
                    null, input.bio(), null);
            account.setArtistId(artists.save(artist).getId());
        }
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException error) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This username is already registered");
        }
        if (role == Role.FAN) {
            FanProfile profile = new FanProfile();
            profile.setUserId(account.getId());
            profile.setDisplayName(account.getDisplayName());
            profile.setBiography(input.bio() == null ? "" : input.bio());
            profile.setInterests(input.interests() == null ? "" : input.interests());
            profiles.save(profile);
        } else if (role == Role.ARTIST) {
            ArtistApplication application = new ArtistApplication();
            application.setArtistAccountId(account.getId());
            application.setApplicantName(account.getDisplayName());
            application.setProposedGenre(input.genre());
            application.setPortfolioLinks(input.portfolioLinks());
            application.setDescription(input.bio());
            applications.save(application);
        }
        return persona(account);
    }

    private Persona persona(UserAccount account) {
        String name = account.getDisplayName();
        String role = switch (account.getRole()) {
            case FAN -> "Fan";
            case ARTIST -> "Artist";
            case ADMIN -> "Admin";
        };
        String avatar = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        return new Persona(account.getId(), account.getArtistId(), account.getUsername(), account.getUsername(),
                name, role, avatar, role);
    }

    public record Login(@NotBlank @Size(max = 255) String username,
                        @NotBlank @Size(max = 128) String password, Role role) {}

    public record Registration(@NotBlank @Size(max = 80) String name,
                               @NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 8, max = 128) String password, Role role,
                               @Size(max = 255) String genre, @Size(max = 255) String location,
                               @Size(max = 2000) String bio, @Size(max = 300) String interests,
                               @Size(max = 4000) String portfolioLinks) {}

    public record Persona(Long id, Long artistId, String username, String email, String name,
                          String role, String avatar, String description) {}
}
