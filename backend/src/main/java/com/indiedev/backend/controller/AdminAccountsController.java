package com.indiedev.backend.controller;

import com.indiedev.backend.model.*;
import com.indiedev.backend.repository.*;
import com.indiedev.backend.service.AccessControlService;
import jakarta.persistence.EntityManager;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/moderation/accounts")
@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
public class AdminAccountsController {
    private final UserAccountRepository accounts;
    private final FanRepository fans;
    private final ArtistRepository artists;
    private final AccessControlService access;
    private final EntityManager entityManager;

    public AdminAccountsController(UserAccountRepository accounts, FanRepository fans, ArtistRepository artists,
                                   AccessControlService access, EntityManager entityManager) {
        this.accounts = accounts;
        this.fans = fans;
        this.artists = artists;
        this.access = access;
        this.entityManager = entityManager;
    }

    @GetMapping
    public List<AccountView> list(@RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId) {
        access.requireRole(callerId, Role.ADMIN);
        return accounts.findAll(Sort.by("username")).stream().map(AccountView::from).toList();
    }

    @PostMapping("/{id}/restore")
    @Transactional
    public AccountView restore(@RequestHeader(name = CurrentUser.HEADER, required = false) Long callerId,
                               @PathVariable Long id, @Valid @RequestBody Restoration input) {
        access.requireRole(callerId, Role.ADMIN);
        UserAccount account = accounts.lockById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found"));
        if (account.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT, "Account is already active");
        entityManager.persist(new AccountRestoration(id, callerId, account.getStatus(), input.reason().strip()));
        account.setStatus(AccountStatus.ACTIVE);
        if (account.getRole() == Role.FAN) {
            fans.findById(id).ifPresent(fan -> {
                fan.setBanned(false);
                fan.setCanLogin(true);
            });
        } else if (account.getRole() == Role.ARTIST && account.getArtistId() != null) {
            artists.findById(account.getArtistId()).ifPresent(artist -> artist.setSuspended(false));
        }
        return AccountView.from(account);
    }

    public record Restoration(@NotBlank @Size(max = 500) String reason) {}

    public record AccountView(Long id, String username, String displayName, Role role, AccountStatus status) {
        static AccountView from(UserAccount account) {
            return new AccountView(account.getId(), account.getUsername(), account.getDisplayName(),
                    account.getRole(), account.getStatus());
        }
    }
}
