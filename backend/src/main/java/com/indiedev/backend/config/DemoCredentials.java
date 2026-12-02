package com.indiedev.backend.config;

import com.indiedev.backend.repository.UserAccountRepository;
import com.indiedev.backend.repository.ArtistRepository;
import com.indiedev.backend.model.Artist;
import com.indiedev.backend.model.Role;
import com.indiedev.backend.model.UserAccount;
import com.indiedev.backend.service.AccountPasswords;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("!test")
@Order(3)
public class DemoCredentials implements ApplicationRunner {
    private static final Map<Long, String> LOGINS = Map.of(
            1L, "fan@test.com", 13L, "admin@test.com", 14L, "garrett@test.com", 15L, "artist@test.com");
    private final UserAccountRepository accounts;
    private final ArtistRepository artists;

    public DemoCredentials(UserAccountRepository accounts, ArtistRepository artists) {
        this.accounts = accounts;
        this.artists = artists;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (long id = 1; id <= 15; id++) {
            accounts.findById(id).filter(account -> account.getPasswordHash() == null).ifPresent(account -> {
                String login = LOGINS.get(account.getId());
                if (login != null && accounts.findByUsernameIgnoreCase(login).isEmpty()) {
                    account.setUsername(login);
                }
                if (account.getId() == 1L && "Demo Fan".equals(account.getDisplayName())) {
                    account.setDisplayName("Nicholas Nolen");
                }
                account.setPasswordHash(AccountPasswords.hash("password"));
            });
        }
        if (accounts.findByUsernameIgnoreCase("jordan@test.com").isEmpty()) {
            saveDemo("jordan@test.com", "Jordan Smith", Role.FAN, null);
        }
        artist("juniper-collective", "The Juniper Collective", "Indie Folk", "Waco, TX",
                "Harmonies, banjos, and campfire ballads from Central Texas.", "Music, Folk, Acoustic");
        artist("miles-bennett", "Miles Bennett", "Jazz", "Austin, TX",
                "Neo-soul saxophone and late-night soundscapes.", "Music, Jazz, Saxophone");
        artist("amara-studio", "Amara Studio", "Visual Art", "Dallas, TX",
                "Abstract oil painting and digital illustration.", "Visual Media, Painting, Illustration");
        artist("sage-and-sound", "Sage & Sound", "Alternative", "Portland, OR",
                "Dream pop and indie electronic textures.", "Mixed-Media, Alternative, Electronic");
        artist("mateo-cruz", "Mateo Cruz", "Street Art", "Austin, TX",
                "Large-scale murals and stencil graffiti.", "Street Art, Graffiti, Murals");
        artist("kora-lin", "Kora Lin", "Digital Art", "San Francisco, CA",
                "Procedural animation and interactive shader art.", "Digital Art, 3D, Animation");
        artist("elena-rostova", "Elena Rostova", "Photography", "New York, NY",
                "Film photography, documentary portraits, and architecture.", "Photography, Documentary, Film");
    }

    private void artist(String username, String name, String genre, String location, String bio, String tags) {
        if (accounts.findByUsernameIgnoreCase(username).isPresent()) return;
        Artist artist = artists.search(name, null, null).stream()
                .filter(candidate -> name.equalsIgnoreCase(candidate.getName()))
                .findFirst().orElseGet(() -> artists.save(new Artist(name, genre, location, null, bio, tags)));
        if (accounts.findByArtistId(artist.getId()).isEmpty()) {
            saveDemo(username, name, Role.ARTIST, artist.getId());
        }
    }

    private void saveDemo(String username, String name, Role role, Long artistId) {
        UserAccount account = new UserAccount();
        account.setUsername(username);
        account.setDisplayName(name);
        account.setRole(role);
        account.setArtistId(artistId);
        account.setPasswordHash(AccountPasswords.hash("password"));
        accounts.save(account);
    }
}
