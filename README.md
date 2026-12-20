# ThirdCam

A client-side **Minecraft 1.21.1 NeoForge** mod that transforms third-person view into a smooth **GTA V / IV style over-the-shoulder camera** while preserving standard Minecraft mining, building, and combat controls.

## Features

- **Over-the-Shoulder Framing**: Clean right/left shoulder offset with subtle vertical lift so your character sits in the lower corner without blocking the center crosshair.
- **Smooth Trailing Physics**: Framerate-independent exponential spring damping on horizontal and vertical movement with a configurable lag clamp.
- **3 Camera Distance Presets**: Cycle smoothly between **Close**, **Medium**, and **Far** distances (just like pressing `V` in GTA V).
- **Dynamic Context Framing**:
  - **Aim Zoom**: Tightens smoothly over the shoulder with subtle FOV zoom when aiming bows, crossbows (charging or loaded), tridents, shields, or holding the Aim key.
  - **Sprint Pullback**: Smoothly eases the camera back while sprinting.
  - **Vehicle & Elytra Chase Cam**: Pulls back, elevates slightly, and centers framing when riding mounts, boats, minecarts, or gliding with an Elytra.
  - **Subtle Strafe Banking**: Optional cinematic roll when strafing or cornering.
- **Two-Stage Anti-Clipping Collision**: Raycasts both eye-to-shoulder and shoulder-to-camera frustum corners to eliminate wall clipping, snapping inward on impact and easing smoothly back out when clear. Hides your local player model if jammed tightly against a wall.
- **GTA-Style Third-Person Cursor (v1.1.0)**: Draws a crisp center reticle while in third person (where vanilla hides the crosshair) with 4 selectable styles (`GTA_DOT`, `GTA_CROSS`, `DOT_ONLY`, `VANILLA`), red target-lock tinting on mobs in reach, dynamic aim reticle ticks, and Minecraft's attack cooldown indicator.
- **Crosshair-Aligned Targeting & 3D Aim Convergence (v1.2.1)**: Decouples camera look angles from player aim while keeping WASD aligned to the camera, converging bows, crossbows, tridents, ender pearls, and thrown projectiles onto the exact 3D block or entity under the center cursor (multiplayer-safe).
- **Inventory / Spatial GUI Close-Up Zoom (v1.3.0)**: Automatically moves the camera closer along the look axis (with optional subtle FOV zoom) when opening inventories or containers so 3D Spatial GUI panels are larger and easier to read while preserving accurate mouse interaction—fully tunable with horizontal sliders in ThirdCam Settings.
- **Custom Settings Screen with Horizontal Sliders (v1.2.0)**: Open **ThirdCam Settings** directly from the **Pause (`ESC`)** or **Options** screen (`ThirdCam...` button), **Mods → ThirdCam → Config**, or in-game with **`F9`** (live unblurred camera preview!). Features tabbed categories (`Camera`, `Feel & Physics`, `Cursor & Aim`), smooth draggable horizontal slider bars for **Camera Distance** (`1.2–16.0` blocks), shoulder offset, height, lag/smoothing, aim zoom, vehicles, and cursor opacity, plus one-click **Reset Defaults**.

## Default Controls

| Key | Action |
| --- | --- |
| `F5` | Switch to Third-Person Back (activates ThirdCam automatically) |
| `F6` | Toggle ThirdCam On / Off (jumps straight into ThirdCam if in First Person) |
| `F8` | Cycle Camera Distance (`Close` → `Medium` → `Far`) |
| `J` | Swap Shoulder (`Right` ↔ `Left`) |
| `Right Alt` (hold) | Manual Over-the-Shoulder Aim Zoom |
| `F9` | Open ThirdCam Settings (live real-time preview) |

## Installation

1. Install **Minecraft 1.21.1** with **NeoForge 21.1.x**.
2. Drop `thirdcam-1.3.0.jar` into your `.minecraft/mods` folder.
3. Launch the game and press `F5` (or `F6`).

## Building from Source

Requires **Java 21**.

```powershell
# Build the mod JAR -> build/libs/thirdcam-1.3.0.jar
.\gradlew.bat build

# Launch Minecraft 1.21.1 NeoForge client for testing
.\gradlew.bat runClient
```

## License

MIT
