# CoScreen

A real web browser, hanging on your wall in Minecraft.

CoScreen puts a flat, opaque screen into the world and runs an embedded Chromium
on it. Not a texture, not a map, not a video file — an actual browser you can
click, scroll and type into without ever leaving the game.

Fabric, **Minecraft 1.21.4**. Client-side only: nothing is installed on the
Minecraft server, and nothing about your world is changed.

> ### Status: watching together is not available yet
>
> Everything below about **single-player use** — the screen, the browser, control
> mode, resizing, audio, languages — works today, and **needs no server at all**.
>
> **Watching together is not finished.** Friends, invitations, shared sessions and
> synchronised playback are still being built: the menu entries are visible and a
> companion server exists behind them, but synchronised playback is not reliable
> yet. Treat it as not there. It is planned for a future release.

---

## What it does

**Put a screen anywhere.** Open the mini menu and spawn a screen; it hangs in the
air where you are looking. Grab it with a quick multi-click and it follows your
crosshair until you click again to drop it. Resize it with two keys — from a
small monitor on a wall to a cinema screen over your base.

**Use it from inside the world.** Press `C` and your crosshair becomes a mouse
pointer: left click to click, mouse wheel to scroll. Click into a text field on
the page and just type — the movement keys keep working the rest of the time, so
you never get stuck. Need the whole window instead? `B` opens the same page as a
fullscreen browser, and the screen stays up in the world behind you.

**A YouTube button** sits on the screen's own panel, next to pause, ±10 seconds,
an address bar, size and volume.

**Sound that behaves like sound.** Audio fades with distance — full volume up to
6 blocks, silence past 40 — and follows Minecraft's master volume. Volume is
per-player and per-screen, and is never sent over the network.

**It stays out of the way.** No frame, no highlight outline when you aim at it,
opaque so the world does not shine through, and drawn unlit so the picture is
readable at night.

**Two languages.** The interface ships in English and Russian, switchable from
the mini menu and independent of Minecraft's own language setting. The choice is
remembered between sessions.

---

## Installing

Drop these into `.minecraft/mods`:

1. `coscreen-1.0.0.jar`
2. [Fabric API](https://modrinth.com/mod/fabric-api) for 1.21.4
3. [MCEF](https://modrinth.com/mod/mcef/version/2.1.6-1.21.4) `2.1.6-1.21.4` (Fabric)

Java 21 is required.

> **First launch.** MCEF downloads Chromium binaries (~200 MB). Until that
> finishes, screens render as grey rectangles. This is normal.

---

## Controls

| Action | How |
|---|---|
| Mini menu | `M` |
| Spawn a screen | menu → *Spawn a screen* |
| **Grab a screen with the mouse** | **3 clicks on it within a second, the 4th grabs it; move the mouse, click to place** |
| Bigger / smaller | `=` / `-` |
| Louder / quieter | `]` / `[`, mute with `N` |
| Remove | `Delete`, or from the screen's panel |
| YouTube | screen panel → **YouTube** button |
| **Control the screen from the world** | `C` — crosshair becomes the pointer, LMB/RMB click, wheel scrolls. Click a search field and just type. `Esc` exits |
| Fullscreen browser | `B`, `Esc` to go back |
| Pause / seek | `K`, or `−10 sec` / `+10 sec` on the panel |
| Friends, invitations | menu → *Friends* / *Invitations* |

Every key is rebindable under Options → Controls, category **CoScreen**.

`C` is captured straight from the mod's own GLFW callback rather than only
through vanilla key dispatch, so it still works when another mod claims the key
first. There is also a fallback: screen panel → *Take control*.

In control mode the keyboard only goes to the browser **while a text field on the
page has focus**, so WASD keeps moving you while you are just watching. Click the
YouTube search box and you type; click elsewhere and you walk again.

---

## Configuration

Runtime settings live in `config/coscreen.properties`, created on first launch:

```properties
# Interface language: en or ru. The mini menu writes this for you.
language=en

# Companion server, used only for watching together. Leave the host empty
# and the mod never tries to connect - single player works either way.
server.host=
server.port=23481
```

An empty `server.host` means the mod never opens a socket at all, and never
complains about it.

Compile-time settings are in `src/main/java/dev/coscreen/Cfg.java`:

```java
BROWSER_WIDTH     = 1920    // off-screen browser resolution
BROWSER_HEIGHT    = 1080
OPAQUE_BACKGROUND = true    // solid plate behind the picture
DRAW_FRAME        = false   // bezel around the screen
HIGHLIGHT_AIMED   = false   // outline whatever you are aiming at
```

Interface strings live in `Lang.java` as `put(key, en, ru)` — that is also where
a third language would go. Code and comments are in English.

---

## Building

```bash
./gradlew build          # Linux / macOS
gradlew.bat build        # Windows
```

The jar lands in `build/libs/coscreen-1.0.0.jar`; the `*-sources.jar` is not
needed.

### In IntelliJ IDEA

1. **File → Open**, pick this folder → *Open as Project*
2. IDEA sees `build.gradle` and offers to import a Gradle project — accept
3. **File → Project Structure → SDK**: JDK **21**
4. Wait for Gradle to fetch Minecraft and MCEF (several minutes the first time)

Loom then generates the run configurations itself — **Minecraft Client** launches
the game with the mod straight from the IDE.

---

## How it is built

The screen is **not** an entity on the Minecraft server. It is drawn client-side
as a flat unlit quad, and its browser is an off-screen Chromium surface uploaded
as a texture every frame.

For watching together (once it lands) the split is:

* **Shared**, through the companion server: URL, play/pause, timecode. This is
  called a *stream*.
* **Local**, per player: where the screen hangs, how big it is, how loud it is.

Every client runs its own Chromium and applies the same commands, so it works
even when players are on different Minecraft servers or in single player. The
traffic is bytes, not video.

Timecode is read out of the page by a small injected JS agent that writes
`CS|time|paused|editing|isAd|url|title` into `document.title`; the mod picks it
up through `CefDisplayHandler.onTitleChange`. The same agent holds the volume on
a timer so it survives YouTube's SPA navigation.

### Protocol

Newline-delimited JSON over TCP, UTF-8. One line is one packet; the `t` field is
the type.

**Client → server**

| `t` | Fields | Meaning |
|---|---|---|
| `hello` | `name`, `ver` | log in, `ver` = 1 |
| `friend_add` / `friend_accept` / `friend_decline` / `friend_remove` | `name` | friendship |
| `invite` / `invite_accept` / `invite_decline` | `name` | invitations |
| `leave` | — | leave the session |
| `stream_new` | `url` | create a screen |
| `stream_remove` | `id` | remove it for everyone |
| `stream_ctl` | `id`, `a`, `v` | `a` = `play`/`pause`/`seek`/`seek_by`/`navigate` |
| `stream_state` | `id`, `time`, `paused`, `title` | owner reports its timecode |
| `where` | `server` | which Minecraft server I am playing on |

**Server → client:** `welcome`, `friends`, `friend_request`, `invite`, `session`,
`stream_new`, `stream_remove`, `stream_ctl`, `stream_state`, `info`, `error`.

The protocol version is checked at `hello`. Raise `PROTOCOL_VERSION` on the
server and `Cfg.PROTOCOL_VERSION` in the mod together.

---

## Known limitations

* Control mode suppresses vanilla left/right click as well as it can (it clears
  `attackKey`/`useKey` every tick), but this is best-effort. For careful
  interaction the fullscreen browser (`B`) is more comfortable.
* While your crosshair is on a screen, left click does not attack or break
  blocks — the grab gesture needs those clicks.
* Screens are drawn unlit, so they always look "lit up". That is deliberate:
  it keeps the picture readable at night.
* Timecode sync relies on the first `<video>` element on the page.
