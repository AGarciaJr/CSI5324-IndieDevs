# ArtistConnect – CSI5324 IndieDevs

ArtistConnect is a web application where independent artists share their work and events, fans discover and follow artists, and administrators review reports and verification applications.

## What changed

- **Persistent MySQL data.** Accounts, profiles, posts and attachments, comments, events, follows, private messages, reports, and moderation outcomes are stored in MySQL. Docker Compose keeps the database in a named volume across application restarts.
- **Real accounts and role checks.** Demo users are seeded in the database. Fans and Artists can register with a password of at least eight characters. Signed-in Administrators can create additional administrator accounts from the admin portal. Passwords are stored as salted hashes, and the backend uses the authenticated session to enforce roles, ownership, and account restrictions.
- **Fan discovery and engagement.** Fans can search by name, style, or location, view artist profiles and upcoming events, follow and unfollow, comment, and submit reports. Nearby search shows the distance to each matching artist.
- **Artist workspace and private messaging.** Artists can edit their profiles, publish and manage multimedia posts, manage events and comments, and apply for verification. Fans and Artists can message registered Fans and Artists. Only participants can read a private conversation.
- **Administrator tools.** Administrators can review verification applications and reports, record decisions, remove reported content, and ban or suspend accounts. **Registered Users** lists usernames, roles, and account statuses. Restoring access requires a reason and records the administrator and previous status.

## Run locally with Docker

### 1. Install the prerequisites

Install [Git](https://git-scm.com/install/) and [Docker Desktop](https://docs.docker.com/desktop/), then open Docker Desktop and wait for the engine to start. On Windows, use Linux containers. You also need a browser and an internet connection for the first build. The containers provide Java, Node.js, and MySQL. The default demo needs no environment file.

Open PowerShell, Terminal, or another shell and check that Git, Compose, and the Docker engine respond.

```sh
git --version
docker compose version
docker info --format '{{.ServerVersion}}'
```

### 2. Get the project

From the folder where you want to save the project, run:

```sh
git clone https://github.com/AGarciaJr/CSI5324-IndieDevs.git
cd CSI5324-IndieDevs
git branch --show-current
```

If your team gave you a demo branch or commit, check it out before building. Docker builds the files in your checkout, so the demo features and credentials below require a version that includes the database-backed login changes. A fresh clone only has changes that have been pushed to GitHub.

### 3. Start the app

Run these commands from the project folder, where `docker-compose.yml` is located.

```powershell
docker compose up --build -d
docker compose ps
```

The first build downloads images and dependencies and may take several minutes. In `docker compose ps`, look for `database` to be **healthy** and for `backend` and `frontend` to be **Up**. The backend may still take a few seconds to finish starting after its container comes up.

### 4. Open the app and sign in

Open [ArtistConnect](http://localhost:3000). Use the hostname `localhost`, because the backend allows browser requests from that origin. Confirm the [artist API](http://localhost:8080/api/artists) returns a JSON list. For a first login, select **Fan** on the [member sign-in page](http://localhost:3000/login), enter `fan@test.com` and `password`, then open **Discover** and search for Luna Park.

### Stop, restart, or update

Use `docker compose restart` to restart the stack or `docker compose stop` to pause it. The MySQL volume retains records in both cases. Sign in again after restarting the backend. Running `docker compose down -v` deletes the database volume and its records.

To resume after stopping, run `docker compose up -d`. After changing branches or pulling code updates, run `docker compose up --build -d` to rebuild the images.

### Troubleshooting

| Symptom | What to check |
| --- | --- |
| Docker cannot connect to the engine | Open Docker Desktop and wait until the engine is running. Run `docker info` again. |
| Compose cannot find its configuration | Change into the cloned `CSI5324-IndieDevs` folder and run the command there. |
| Build fails while downloading dependencies | Check internet access and retry the build. The first build needs Docker Hub, the npm registry, and Maven repositories. |
| Port is already allocated | Check for another local server or container using ports `3000`, `8080`, or `3306`. Stop the conflicting service if it is safe to do so, then rerun Compose. |
| The page opens but artists or sign-in fail | Use `http://localhost:3000`, check the artist API, and inspect `docker compose logs --tail 50 backend database`. |
| A demo account cannot sign in | Check the selected role and entry point, then confirm your checkout includes the demo account changes. |

## Demo accounts

All listed accounts use the local demo password `password`. Select the matching role on the member sign-in page.

| Role | Demo accounts | Entry point |
| --- | --- | --- |
| Fan | Nicholas Nolen (`fan@test.com`), Jordan Smith (`jordan@test.com`) | [Member sign-in](http://localhost:3000/login) |
| Artist | William Waweru (`artist@test.com`), Luna Park (`luna-park`), The Juniper Collective (`juniper-collective`) | [Member sign-in](http://localhost:3000/login) |
| Administrator | Admin Alex (`admin@test.com`), Admin Garrett (`garrett@test.com`) | [Admin portal](http://localhost:3000/admin) |

Additional Artist usernames include `the-riverbeds`, `marisol-vega`, `northside-brass`, `brazos-static`, `cottonland-strings`, `miles-bennett`, `amara-studio`, `sage-and-sound`, `mateo-cruz`, `kora-lin`, and `elena-rostova`. Fans and Artists can also [register](http://localhost:3000/register) with their own credentials.

## Demo walkthroughs

- **Nearby search:** Sign in as a Fan and open **Discover**. For an Austin example, enter a distance of `20` km, latitude `30.2672`, and longitude `-97.7431`. Look for Luna Park and its distance. You can leave both coordinates blank if the Fan already has a saved location.
- **Private messages:** Sign in as a Fan and open **Messages → New Conversation**. Find William Waweru and send a message. Sign in as William in a separate browser profile or private window and reply. Reopen the Fan’s Messages tab to read the reply.
- **Verification and moderation:** Register an Artist and submit the portfolio and statement in the registration form. Sign in as an Administrator to review the application in **Verifications**. Use **Report Queue** for report decisions and **Registered Users** to inspect account statuses or restore access.

## Development checks

For backend tests, use JDK 21 and run the Maven wrapper from `backend`. Tests use a separate H2 database. The running demo uses MySQL.

```powershell
.\mvnw.cmd test
```

On macOS and Linux, use `./mvnw test`. For frontend checks, use Node.js 20.9 or newer and run these commands from `frontend`.

```sh
npm ci
npm run lint
npx tsc --noEmit
npm run build
```

The older browser scripts in `frontend/tests` predate credential-based login. Use the demo walkthroughs above to check the current sign-in flows.
