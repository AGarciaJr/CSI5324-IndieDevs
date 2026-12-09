# ArtistConnect — CSI5324 IndieDevs

ArtistConnect is a full-stack web application built for **CSI 5324 (Software Engineering)** by team **IndieDevs**. It connects independent artists and fans through creator discovery, multimedia posts, live events, private messaging, and administrator moderation workflows.

## Stack & Repository Layout

- **`backend/`** — Java 21 / Spring Boot (`4.1.2-SNAPSHOT`) REST API with MySQL 8.4 persistence (and in-memory H2 for tests)
- **`frontend/`** — Next.js 16 / React 19 / TypeScript web client
- **`docker-compose.yml`** — Local stack orchestrating `database` (MySQL 8.4), `backend` (port `8080`), and `frontend` (port `3000`)
- **`Documentation/`**, **`Deliverables/`**, **`Wiki/`** — UML/domain diagrams, use-case specs, slides, and team wiki

## Features

- **Discovery & Recommendations:** Search artists by name, genre, or location (with kilometer radius/coordinate filtering for Fans), browse public artist profiles and upcoming events, and view personalized **For You** matches computed from interaction history and genre affinities (with cold-start suggestions for new accounts).
- **Fan Community:** Register and sign in, manage fan profiles and interest visibility toggles, follow/unfollow artists, comment on posts, submit content/account reports with evidence snapshots, and track submitted report statuses.
- **Artist Workspace:** Edit artist profiles, publish posts with image/audio/video attachments and comment/visibility settings, hide or delete comments and block/unblock commenters, create and update events (drafts, pending approval, published, physical or virtual, capacity, and USD ticket tiers), and submit verification applications upon registration.
- **Private Messaging:** Direct conversations between registered Fans and Artists, restricted to conversation participants.
- **Admin Moderation:** Review pending artist verification applications (**Verifications**), resolve reports and remove reported content (**Report Queue**), adjudicate ban appeals with conflict-of-interest enforcement preventing the banning admin from reviewing their own ban (**Ban Appeals**), suspend or unsuspend artists (**Artist Directory**), inspect and restore restricted accounts with audit reasons (**Registered Users**), and create additional administrator accounts.
- **Authentication & Persistence:** Session-cookie authentication with salted PBKDF2-HMAC-SHA256 password hashing, server-side role and ownership checks, and persistent MySQL storage via the `db-data` Docker volume.

## Running Locally with Docker

### Prerequisites

- Git
- Docker and Docker Compose (ports `3000`, `8080`, and `3306` must be free; internet access is required for the first build)

### Start the Stack

```sh
git clone https://github.com/AGarciaJr/CSI5324-IndieDevs.git
cd CSI5324-IndieDevs
docker compose up --build -d
docker compose ps
```

Wait until `database` reports `healthy` and `backend` and `frontend` are `Up` (the backend may take a few seconds to finish initializing and seeding the database).

- **Web app:** [http://localhost:3000](http://localhost:3000) (use `localhost`, as backend CORS and session cookies are configured for `http://localhost:3000`)
- **Backend API check:** [http://localhost:8080/api/artists](http://localhost:8080/api/artists)

### Lifecycle Commands

```sh
docker compose stop          # Pause containers while preserving MySQL data
docker compose up -d         # Resume stopped containers
docker compose restart       # Restart services (sign in again after restarting backend)
docker compose up --build -d # Rebuild images after pulling code changes
docker compose down -v       # Stop containers and delete the db-data volume to reset seed data
```

If startup or requests fail, inspect logs with `docker compose logs --tail 50 backend database`.

## Demo Accounts

All seeded accounts use the password `password`. Fans and Artists can also register new accounts at [`/register`](http://localhost:3000/register) (passwords must be at least 8 characters).

| Role | Demo accounts | Sign-in page |
| --- | --- | --- |
| **Fan** | Nicholas Nolen (`fan@test.com`), Jordan Smith (`jordan@test.com`) | [`/login`](http://localhost:3000/login) |
| **Artist** | William Waweru (`artist@test.com`), Luna Park (`luna-park`), The Juniper Collective (`juniper-collective`) | [`/login`](http://localhost:3000/login) |
| **Administrator** | Admin Alex (`admin@test.com`), Admin Garrett (`garrett@test.com`) | [`/admin`](http://localhost:3000/admin) |

Additional seeded Artist usernames: `the-riverbeds`, `marisol-vega`, `northside-brass`, `brazos-static`, `cottonland-strings`, `miles-bennett`, `amara-studio`, `sage-and-sound`, `mateo-cruz`, `kora-lin`, and `elena-rostova`.

## Walkthroughs

- **Nearby search:** Sign in as a Fan, open **Discover**, and search with distance `20` km, latitude `30.2672`, and longitude `-97.7431` to see Luna Park and its calculated distance. Leave coordinates blank to use the Fan's saved location.
- **Private messaging:** Sign in as a Fan, open **Messages → New Conversation**, and message William Waweru. Sign in as `artist@test.com` in a separate browser profile or private window to reply.
- **Verification & moderation:** Submit an Artist application at [`/register/artist`](http://localhost:3000/register/artist), then sign in at [`/admin`](http://localhost:3000/admin) to review **Verifications**, **Report Queue**, **Ban Appeals**, **Artist Directory**, and **Registered Users**.

## Development Checks

### Backend (`backend/`)

Requires JDK 21. Runs 97 JUnit tests against an in-memory H2 database (`test` profile):

```sh
./mvnw test      # macOS / Linux
.\mvnw.cmd test  # Windows
```

### Frontend (`frontend/`)

Requires Node.js 20.9 or newer:

```sh
npm ci
npm run lint
npx tsc --noEmit
npm run build
```

Note: The legacy Playwright scripts in `frontend/tests/` predate session-based authentication and are not updated for the current login flow.

## Team

- **Garrett DeYong** — Project Manager
- **Nicholas Nolen** — Requirements Engineer
- **William Waweru** — Design Engineer
- **Gan-Orgil Gantumur** — Quality Assurance Engineer
- **Alex Garcia** — Project Librarian
