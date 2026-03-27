# LapKey Server — Windows Laptop Agent

A tiny HTTP server that lets your Android app control your laptop remotely.

## Quick Start

### 1. Build
Double-click `build.bat` — it handles everything:
- Installs GraalVM 21 (via winget)
- Installs Visual C++ Build Tools (needed by GraalVM on Windows)
- Installs Maven
- Builds a native `.exe` (AOT compiled, ~5ms startup)

> **Important for native build**: Run `build.bat` from an
> **"x64 Native Tools Command Prompt for VS 2022"** (search in Start Menu).
> For a plain JAR (no native), any terminal works.

### 2. Run
```
run.bat
```
On first run it prints your secret token and saves it to `lapkey.properties`:
```
[lapkey] ★ TOKEN: a3f9c1b2...
[lapkey] ★ Copy this into your Android app.
[lapkey] Server running on http://localhost:7474
```

### 3. Test locally
```
curl http://localhost:7474/api/ping
curl -X POST http://localhost:7474/api/cmd/lock -H "X-Lapkey-Token: YOUR_TOKEN"
```

---

## Supported Commands

| Command        | Effect                          |
|----------------|---------------------------------|
| `lock`         | Win+L — lock screen             |
| `sleep`        | Put laptop to sleep             |
| `mute`         | Toggle mute                     |
| `volumeup`     | Volume up                       |
| `volumedown`   | Volume down                     |
| `playpause`    | Media play/pause                |
| `taskmanager`  | Open Task Manager (Ctrl+Shift+Esc) |
| `screenshot`   | Win+Shift+S — Snipping Tool     |

---

## API Reference

### `GET /api/ping`
Health check. Returns `{"status":"ok","time":"..."}`.

### `GET /api/commands`
Lists all available commands.

### `POST /api/cmd/{command}`
Execute a command.

**Headers:**
```
X-Lapkey-Token: your_token_here
```

**Response:**
```json
{"status":"executed","command":"lock"}
```

---

## Security
- Token is required on every command request
- Per-IP rate limiting: 10 requests per 60 seconds
- Token stored in `lapkey.properties` (never committed to git)
- Add `lapkey.properties` to `.gitignore`

---

## Changing Your Token
Edit `lapkey.properties`:
```properties
token=your_new_token_here
```
Or set environment variable before running:
```
set LAPKEY_TOKEN=your_token
run.bat
```

---

## Next Steps
1. **Cloudflare Tunnel** — expose `localhost:7474` to the internet with a stable URL
2. **Android App** — buttons that call your Cloudflare URL with your token
