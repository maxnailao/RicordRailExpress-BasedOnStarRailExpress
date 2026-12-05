# Mod Integration Guide (RicordRailExpress / Wathe / NoellesRoles)

Apply these steps only when working inside a RicordRailExpress / StarRailExpress / NoellesRoles mod repository.

## 1. Sprite Output Location

Save the verified `14×17` PNG to:

```text
src/main/resources/assets/noellesroles/textures/gui/sprites/hud/mood_<role_id>.png
```

Where `<role_id>` matches `role.identifier().getPath()` (lowercase snake_case, e.g. `corrupt_cop`).

## 2. Register in `HudMoodRenderer.java`

File: `src/main/java/io/wifi/starrailexpress/client/gui/HudMoodRenderer.java`

Both the in-game top-left mood HUD (`HudMoodRenderer.renderCivilian` / `renderKiller`) and the role encyclopedia (`RoleIntroduceScreen.java`) resolve textures through `HudMoodRenderer.getMoodIconByTeam(SRERole)` and `getMoodTextureByTeam(SRERole)`.

Choose the registration branch matching `RoleTeam.of(role)`:

- **Independent-win neutral (`RoleTeam.NEUTRAL_INDEPENDENT_WIN`)**:
  Add `"<role_id>"` in alphabetical order to `ROLE_MOOD_FLAG_IDS`:
  ```java
  private static final Set<String> ROLE_MOOD_FLAG_IDS = Set.of(
          ..., "candlebearer", "corrupt_cop", "cuckoo", ...);
  ```
- **Other teams with a dedicated per-role flag** (e.g. Four Horsemen or special non-independent roles):
  Add a case inside the `noellesroles` namespace `switch (path)` at the top of `getMoodIconByTeam(SRERole)`:
  ```java
  if (role != null && "noellesroles".equals(role.identifier().getNamespace())) {
      String path = role.identifier().getPath();
      switch (path) {
          case "white_knight_pestilence", "red_knight_strife",
               "black_knight_famine", "pale_knight_death", "<role_id>":
              return Noellesroles.id("hud/mood_" + path);
          default:
      }
  }
  ```

## 3. Verify Build (Offline)

Check `.vscode/README-vscode.md` (if present) for machine-local JDK 21 and `GRADLE_USER_HOME` settings, then run an incremental offline build check:

```bash
gradlew.bat compileJava processResources --console=plain --offline
```

For visual in-game verification, launch the client (`gradlew.bat runClient --offline`) and check both the role encyclopedia (`RoleIntroduceScreen`) and top-left HUD in a match.
