/* Checks that the acting account exists, is in good standing, and has the role a use case requires.
 * Fan, Artist, and Admin use cases each call requireRole before doing any work.
 */

package com.indiedev.backend.service;

import com.indiedev.backend.model.Artist;
import com.indiedev.backend.model.Role;
import com.indiedev.backend.model.UserAccount;
import com.indiedev.backend.repository.ArtistRepository;
import com.indiedev.backend.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@Service
public class AccessControlService {

    private final UserAccountRepository userAccountRepository;
    private final ArtistRepository artistRepository;

    public AccessControlService(UserAccountRepository userAccountRepository, ArtistRepository artistRepository) {
        this.userAccountRepository = userAccountRepository;
        this.artistRepository = artistRepository;
    }

    // An active artist account whose public profile exists and is not suspended
    public UserAccount requireArtist(Long userId) {
        UserAccount account = requireRole(userId, Role.ARTIST);
        if (account.getArtistId() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Create your artist profile first");
        }
        Artist artist = artistRepository.findById(account.getArtistId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Create your artist profile first"));
        if (artist.isSuspended()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This artist profile is suspended");
        }
        return account;
    }

    // An artist acting on their own profile
    public UserAccount requireArtistOwner(Long userId, Long artistId) {
        UserAccount account = requireArtist(userId);
        if (!account.getArtistId().equals(artistId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only manage your own artist profile");
        }
        return account;
    }

    // The viewer of a public page: empty for guests and unknown or inactive accounts
    public Optional<UserAccount> viewer(Long userId) {
        return userId == null ? Optional.empty()
                : userAccountRepository.findById(userId).filter(UserAccount::isActive);
    }

    public UserAccount requireRole(Long userId, Role requiredRole) {
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue");
        }
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown account"));
        if (!account.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is " + account.getStatus().name().toLowerCase());
        }
        if (account.getRole() != requiredRole) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only " + requiredRole.name().toLowerCase() + " accounts can do this");
        }
        return account;
    }

    public UserAccount requireAnyRole(Long userId, Role... allowedRoles) {
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in to continue");
        }
        UserAccount account = userAccountRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown account"));
        if (!account.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is " + account.getStatus().name().toLowerCase());
        }
        for (Role r : allowedRoles) {
            if (account.getRole() == r) {
                return account;
            }
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only authorized accounts can do this");
    }

}
