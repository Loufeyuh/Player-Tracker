# PlayerTracker 1.0.1 — Minecraft Java 26.2 / Purpur

## Features
- `/compass` gives a uniquely tagged tracking compass and opens the player selector.
- Right-click the special compass to reopen the selector.
- Click an online player's head to track their most recently pinged location.
- Records online players at startup and every 45 minutes (server ticks).
- Broadcasts a combined public location report after each ping.
- The compass needle is set to the saved location; the action bar shows distance while holding the tracker compass.
- Locations are snapshots, not live tracking. A target's movement is only reflected at the next ping.
- Different-world tracking is reported; compass navigation is meaningful when you are in the same world.

## Build requirements
- JDK 25
- Maven 3.9+
- Internet access to Maven Central and the PaperMC Maven repository

Build with:
```sh
mvn clean package
```
Output: `target/playertracker-1.0.1.jar`

## Build using GitHub Actions (no local Java/Maven setup)
1. Create a new GitHub repository.
2. Upload the contents of this project to the repository's `main` branch (including the `.github` folder).
3. Open the repository's **Actions** tab and run **Build PlayerTracker** (or let the first push trigger it).
4. Open the completed workflow run and download the `PlayerTracker-1.0.1` artifact.
5. Extract the downloaded artifact ZIP. It contains `playertracker-1.0.1.jar`.
6. Upload that JAR to the server's `plugins` folder and restart.

## Notes
- The JAR is compiled against Paper API 26.2, which is also supplied by Purpur; no Paper/Purpur classes are bundled in the plugin.
- Java 25 is required by the 26.2 toolchain. The build workflow provisions Java 25.
- Snapshots are in memory and reset on server restart; a fresh snapshot is taken shortly after startup.
- The 45-minute scheduler uses ticks, so server lag can stretch the real-world interval.
- The public report exposes exact coordinates to everyone, as requested.
