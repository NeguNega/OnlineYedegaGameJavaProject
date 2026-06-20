# Yedega Board Game(የደጋ ጨዋታ)

A networked two- or three-player board game built with Java and JavaFX. Players compete on a 3×3 or 5×5 grid, placing and then moving pieces to form a complete line — or to block every opponent from moving.

---

## Table of Contents

- [Game Rules](#game-rules)
- [Architecture](#architecture)
- [Project Structure](#project-structure)
- [Prerequisites](#prerequisites)
- [Database Setup](#database-setup)
- [Building](#building)
- [Running](#running)
- [Gameplay Guide](#gameplay-guide)
- [Configuration](#configuration)
- [Known Limitations](#known-limitations)

---

## Game Rules

### Board modes
| Mode | Board | Players | Pieces per player |
|------|-------|---------|-------------------|
| Standard | 3 × 3 | 2 | 3 |
| Extended | 5 × 5 | 2 or 3 | 5 |

### Phase 1 — Placement
Players take turns placing one piece per turn on any empty cell until every player has placed all their pieces.

### Phase 2 — Movement
Players take turns moving one of their pieces one step at a time.

**Legal steps:**
- Orthogonal (up / down / left / right) — always allowed.
- Diagonal — **only** when both the source and destination cell lie on one of the two main board diagonals (top-left → bottom-right, or top-right → bottom-left).

### Win conditions
- **Straight line win** — fill an entire row, column, or main diagonal with your pieces.
- **Blocking win** — leave every opponent with no legal move available.

A win can be achieved during either phase. The winning cells are highlighted in gold.

---

## Architecture

The application follows a client/server model. The server and client are separate processes that communicate over a local TCP socket using Java object serialisation.

```
┌─────────────────────────────────┐      TCP socket       ┌──────────────────────────┐
│           MainServer            │ ◄───────────────────► │       MainClient         │
│                                 │    Message objects     │    (JavaFX Application)  │
│  ClientHandler  ×  N threads    │                        │                          │
│  GameRoom  (active games)       │                        │  LobbyView               │
│  ServerState  (shared state)    │                        │  GameView                │
│  Board  (game logic)            │                        │  LocalGameSession (AI)   │
│  DatabaseManager  (MySQL)       │                        │                          │
└─────────────────────────────────┘                        └──────────────────────────┘
```

**Port discovery** — the server binds to a random free port and writes it to `port.dat`. The client reads that file before connecting, so no port is hardcoded.

**Message protocol** — every exchange is a serialised `Message(MessageType, Object)`. Message types cover auth, matchmaking, gameplay, the invite system, and the lobby player list.

**Local play** — `LocalGameSession` runs entirely on the client with no server involvement. A trivial AI controls non-human players by picking the first legal move.

---

## Project Structure

```
YedegaBoardGame/
├── pom.xml
├── port.dat                        ← generated at runtime
├── src/
│   ├── Main.java                   ← startup hint only
│   ├── client/
│   │   ├── MainClient.java         ← JavaFX entry point, login screen
│   │   ├── LobbyView.java          ← lobby, matchmaking, invites
│   │   ├── GameView.java           ← board rendering and input
│   │   └── LocalGameSession.java   ← offline AI session
│   ├── server/
│   │   ├── MainServer.java         ← server entry point
│   │   ├── ClientHandler.java      ← per-client message handler
│   │   ├── GameRoom.java           ← active game logic
│   │   ├── Board.java              ← board state and rules
│   │   └── ServerState.java        ← connected players, queues, invites
│   ├── network/
│   │   ├── ConnectionHandler.java  ← socket read/write wrapper
│   │   ├── Message.java            ← serialisable message envelope
│   │   └── MessageType.java        ← all message type constants
│   ├── database/
│   │   └── DatabaseManager.java    ← MySQL login/register
│   ├── portGetter/
│   │   └── Port.java               ← port.dat read/write helper
│   └── resources/
│       ├── style.css               ← dark theme stylesheet
│       └── YedegaGame.png          ← window icon
```

---

## Prerequisites

| Requirement | Version |
|-------------|---------|
| JDK | 21 or later |
| Maven | 3.8 or later |
| MySQL | 8.0 or later |

---

## Database Setup

The application does **not** create the database or tables automatically. You must create them once before the first run.

```sql
CREATE DATABASE yedega_game


USE yedega_game;

CREATE TABLE users (
    id       INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL
);
```

Default connection details (overridable via environment variables — see [Configuration](#configuration)):

| Setting | Default                |
|---------|------------------------|
| Host | `localhost`            |
| Port | `generated at runtime` |
| Database | `yedega_game`          |
| User | `root`                 |
| Password | `root123`              |

> **Note:** passwords are currently stored in plain text. Hashing (e.g. BCrypt) should be added before any public deployment.

---

## Building

```bash
mvn clean package
```

This compiles all sources and packages the application. Dependencies (JavaFX 21.0.4, MySQL Connector 8.0.33) are resolved automatically by Maven.

---

## Running

The server must be started before any clients.

### 1. Start the server

```bash
mvn exec:java -Dexec.mainClass="server.MainServer"
```

Or run `server.MainServer` directly from your IDE. The console will print the port it bound to:

```
Server started on port: e.g. 54321(It depends on every run)
```

### 2. Start the client

```bash
mvn javafx:run
```

Or run `client.MainClient` from your IDE. Multiple client instances can be started for testing multiplayer.

### 3. Login or Register

Enter a username and password, then click **LOGIN** or **REGISTER**.

---

## Gameplay Guide

### Online multiplayer

1. After logging in you land in the **lobby**.
2. Choose a **board size** (3×3 or 5×5) and **player count** (2 or 3 — only available for 5×5).
3. Click **Play Online** to join a matchmaking queue. The game starts automatically when enough players have queued for the same mode.

### Direct invite

1. The **Online Players** panel on the right shows all logged-in players.
   - Players shown in grey with *(in game)* are busy and cannot be invited.
2. Select an available player and click **Invite Player**.
3. The target sees a confirmation dialog and can **Accept** or **Decline**.
4. If multiple players invite the same person simultaneously, the invites are queued and shown one at a time — no invite is silently dropped.

### Local play (vs Computer)

1. Choose board size and player count, then click **Play with Computer**.
2. You are always Player 1. The computer controls all other players with a simple first-legal-move AI.
3. No server connection is needed for local play.

### In-game controls

| Button | Action |
|--------|--------|
| **Pause** | Freezes input (your pieces cannot be moved) |
| **Resume** | Resumes the game |
| **Exit Game** | Forfeits and returns to the lobby |
| **Replay** | Joins a new game with the same settings (online) or restarts locally |
| **Back to Lobby** | Returns to the lobby without replaying |

### Placement phase

Click any empty cell to place your piece.

### Movement phase

1. Click one of **your own** pieces to select it (highlighted in red).
2. Click a valid adjacent empty cell to move there.
3. Click the same piece again to cancel the selection.

---

## Configuration

All database settings can be overridden with environment variables — no recompile needed.

| Variable | Default       | Description |
|----------|---------------|-------------|
| `YEDEGA_DB_HOST` | `localhost`   | MySQL host |
| `YEDEGA_DB_PORT` | `-`           | MySQL port |
| `YEDEGA_DB_NAME` | `yedega_game` | Database name |
| `YEDEGA_DB_USER` | `root`        | MySQL username |
| `YEDEGA_DB_PASSWORD` | `root123`     | MySQL password |

Example (Linux / macOS):
```bash
export YEDEGA_DB_PASSWORD=mysecurepassword
mvn exec:java -Dexec.mainClass="server.MainServer"
```

Example (Windows CMD):
```cmd
set YEDEGA_DB_PASSWORD=mysecurepassword
mvn exec:java -Dexec.mainClass="server.MainServer"
```

---

## Known Limitations

- **Plain-text passwords** — no hashing is applied. (!Do not use real passwords).
- **Localhost only** — the client always connects to `localhost`. Remote play requires changing the host in `MainClient.connectToServer()`.
- **Thread pool cap** — the server thread pool is fixed at 10 concurrent connections (`MainServer.THREAD_POOL_SIZE`).
- **Invite board size** — games started via direct invite always use a 3×3 board. Board size selection for invites is not yet implemented.
- **CHAT message type** — defined in `MessageType` but not yet implemented.
- **No reconnection** — if a client disconnects mid-game, the remaining player wins automatically and both must restart their clients to play again.
