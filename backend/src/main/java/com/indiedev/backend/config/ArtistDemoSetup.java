/* Gives the artist@test.com login (William Waweru) a real account, artist profile, and starter posts.
 * Runs after DatabaseSeeder and is safe to run on every start: databases seeded before this existed are
 * brought up to date, and nothing already stored is overwritten.
 */

package com.indiedev.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(2)
@Profile("!test")
public class ArtistDemoSetup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ArtistDemoSetup.class);

    // Below 1000, where generated ids start. The frontend maps artist@test.com to this account.
    private static final long ARTIST_ID = 9;
    private static final long ACCOUNT_ID = 15;

    private final JdbcTemplate jdbc;

    public ArtistDemoSetup(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        // ddl-auto=update never widens a column, so older databases still cap posts at 255 characters
        String type = jdbc.queryForObject("""
                SELECT DATA_TYPE FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'posts' AND COLUMN_NAME = 'post_text'
                """, String.class);
        if ("varchar".equalsIgnoreCase(type)) {
            jdbc.execute("ALTER TABLE posts MODIFY post_text TEXT");
        }

        Integer taken = jdbc.queryForObject("""
                SELECT (SELECT COUNT(*) FROM user_accounts WHERE id = ? OR username = 'artist@test.com')
                     + (SELECT COUNT(*) FROM artists WHERE id = ?)
                """, Integer.class, ACCOUNT_ID, ARTIST_ID);
        if (taken != null && taken > 0) {
            return;
        }

        jdbc.update("""
                INSERT INTO artists (id, name, genre, location, bio, tags, is_suspended, latitude, longitude)
                VALUES (?, 'William Waweru', 'Indie Folk', 'Waco, TX',
                        'Acoustic storytelling, heartfelt guitar work, and community-driven indie sessions.',
                        'Music, Acoustic, Singer, Storyteller, Live Sessions', FALSE, 31.5493, -97.1467)
                """, ARTIST_ID);
        jdbc.update("""
                INSERT INTO user_accounts (id, username, display_name, role, status, artist_id)
                VALUES (?, 'artist@test.com', 'William Waweru', 'ARTIST', 'ACTIVE', ?)
                """, ACCOUNT_ID, ARTIST_ID);
        jdbc.update("""
                INSERT INTO posts (poster_id, post_date, is_public, comments_allowed, post_text, hidden) VALUES
                    (?, DATE_SUB(NOW(), INTERVAL 2 DAY), TRUE, TRUE,
                     'Thank you to everyone who joined us for the Waco acoustic night! Grateful for this community and our shared love for grassroots storytelling.', FALSE),
                    (?, DATE_SUB(NOW(), INTERVAL 1 DAY), TRUE, TRUE,
                     'Late night acoustic session in the studio. Working on a new single exploring the Texas sunset and warm analog tape warmth.', FALSE)
                """, ACCOUNT_ID, ACCOUNT_ID);
        jdbc.update("""
                INSERT INTO comments (post_id, author_id, author_name, author_role, content, created_at, visibility_status, hidden)
                SELECT MAX(id), 1, 'Demo Fan', 'Fan', 'Love the warm acoustic guitar tone on this track!',
                       DATE_SUB(NOW(), INTERVAL 2 HOUR), 'VISIBLE', FALSE
                FROM posts WHERE poster_id = ?
                """, ACCOUNT_ID);
        log.info("Added the artist@test.com demo artist.");
    }
}
