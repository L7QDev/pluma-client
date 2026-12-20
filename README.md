# Pluma Client

**Pluma Client** is a free, independent desktop launcher and Java 8 performance/HUD client for **Minecraft: Java Edition 1.8.9**. Its purpose is to give players a clean, isolated runtime with frame-time rendering optimizations (asynchronous entity and particle culling), modern interface styling, and fair-play client-side quality-of-life HUD widgets (FPS, CPS, Keystrokes, Coordinates, Armor/Potion status, Bossbar, Scoreboard, and Chat customization).

**Official Account Requirement:** Pluma Client **strictly requires an official Microsoft account with a verified, legitimately purchased Minecraft: Java Edition license**. Before any game session can launch, the client verifies both Minecraft Services store entitlements (`/entitlements/mcstore`) and an official game profile (`/minecraft/profile`).

---

## Privacy & Authentication

Authentication is performed exclusively through **official Microsoft OAuth 2.0 (Authorization Code Flow with PKCE S256)** in the user's default system browser, never inside an embedded WebView. **Pluma Client never sees, handles, intercepts, or stores your Microsoft password.** Session tokens are encrypted at rest on your device using Windows DPAPI (`CryptProtectData`) and are never transmitted to any third-party or project server, with zero telemetry or advertisements.

---

## Screenshots

### Desktop Launcher — Home & Official Microsoft Sign-In
![Pluma Client Desktop Launcher Home](docs/screenshots/launcher-home.png)

### Official Microsoft OAuth 2.0 + PKCE Account Settings
![Pluma Client Microsoft Account Settings](docs/screenshots/launcher-account.png)

### Native Fair-Play HUD & Visual Modules
![Pluma Client Native Mods](docs/screenshots/launcher-mods.png)

---

## Key Technical & EULA Safeguards

- **Official Microsoft Authentication Flow:** Public native client using RFC 8252 loopback redirect (`http://localhost:<ephemeral-port>/callback`, registered as `http://localhost/callback` in Microsoft Entra ID), PKCE S256, CSRF `state` validation, and minimal scopes (`XboxLive.signin offline_access`). All auth requests are restricted by an HTTPS host allowlist to `login.microsoftonline.com`, `user.auth.xboxlive.com`, `xsts.auth.xboxlive.com`, and `api.minecraftservices.com`.
- **Mandatory Ownership Enforcement:** `msa_auth.verify_minecraft_ownership_and_profile()` and `core.validate_verified_auth_session()` require a valid Minecraft Services access token, verified Java Edition entitlement (`product_minecraft` / `game_minecraft`), and official UUID/username before launching.
- **Zero Binary Redistribution:** Official Minecraft `1.8.9.jar`, Mojang libraries, and game assets are downloaded directly from official Mojang/Minecraft HTTPS CDNs (`piston-meta.mojang.com`, `piston-data.mojang.com`, `launchermeta.mojang.com`, `launcher.mojang.com`, `libraries.minecraft.net`, `resources.download.minecraft.net`), and Forge dependencies from `maven.minecraftforge.net`, verified by expected size and SHA-1 digest prior to atomic replacement. OptiFine is not bundled or redistributed; users may optionally import their own `OptiFine_1.8.9_HD_U_M5.jar` downloaded from `https://optifine.net/downloads` (verified by SHA-1).
- **Fair Play & Original Mojang Assets:** All 47 client-side modules focus strictly on HUD telemetry, visual ergonomics, and rendering performance—vanilla gameplay mechanics remain untouched, and official Mojang player skins and capes are preserved without override.
- **One-Click Revocation & Sign-Out:** Signing out removes the local DPAPI-encrypted session file (`data/auth-session.dpapi`) immediately and links directly to `https://account.live.com/consent/Manage`.

---

## Repository Structure

| Path | Description |
|---|---|
| `safe-launcher/msa_auth.py` | Official Microsoft OAuth 2.0 + PKCE, Xbox Live, XSTS, Minecraft Services ownership check, and Windows DPAPI storage |
| `safe-launcher/msa_config.json` | Configurable Microsoft Entra ID Application (Client) ID (also configurable via `PLUMA_MSA_CLIENT_ID` or Settings UI) |
| `safe-launcher/core.py` | Official Mojang/Forge HTTPS downloader, SHA-1 verifier, path confinement, and authenticated JVM launcher |
| `safe-launcher/app.py` | Desktop UI host (`pywebview`) and Windows system tray (`tray.py`) |
| `safe-launcher/ui/` | Desktop launcher frontend (HTML/CSS/JS) |
| `safe-launcher/tests/` | Automated unit tests for security, HTTPS allowlist, loader merging, OAuth PKCE, ownership enforcement, and DPAPI |
| `client/` | Java 8 HUD & client-side rendering engine source and deterministic build script (`client/build.py`) |
| `installer/` | Windows GUI setup installer (`pluma_installer.py`) and packager (`build_installer.py`) |
| `docs/screenshots/` | Real screenshots of the Pluma Client desktop application |

---

## Running Tests & Building from Source

### 1. Run Automated Unit Tests (Python 3.12+)
```powershell
$env:PYTHONPATH = "safe-launcher"
python -m unittest discover -s safe-launcher/tests -v
```

### 2. Run the Desktop Launcher Locally
```powershell
pip install -r requirements.txt
python safe-launcher/app.py
```

Configure your Microsoft Entra ID Application (Client) ID (with Redirect URI `http://localhost/callback` under *Mobile and desktop applications* and *Allow public client flows* enabled) in one of three ways:
- `safe-launcher/msa_config.json` (`"client_id": "<your-app-uuid>"`)
- Environment variable `PLUMA_MSA_CLIENT_ID=<your-app-uuid>`
- Inside the launcher: **Configurações → Conta Microsoft**

### 3. Build Java 8 Client Engine (JDK 8+)
```powershell
python client/build.py --libs-root "<path-to-minecraft-libraries>"
```

### 4. Build Windows Executable & Installer
```powershell
$root = (Get-Location).Path
python -m PyInstaller --noconfirm --onefile --windowed --name Pluma `
  --icon "$root\safe-launcher\assets\pluma-client.ico" `
  --distpath "$root\safe-launcher" --workpath "$root\installer\build\pluma_pyi" --specpath "$root\installer\build\pluma_pyi" `
  --add-data "$root\safe-launcher\ui;ui" --add-data "$root\safe-launcher\assets;assets" `
  --add-data "$root\safe-launcher\msa_config.json;." `
  --hidden-import webview.platforms.edgechromium --hidden-import pythonnet `
  --exclude-module numpy --exclude-module matplotlib --exclude-module scipy `
  "$root\safe-launcher\app.py"

python installer/build_installer.py
```

Pre-built review Windows installer binaries (`PlumaClient-Setup-1.0.0.exe`) are published under [GitHub Releases](../../releases); live Microsoft sign-in activates once the Microsoft Entra ID Application (Client) ID is approved and configured.

---

NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.
