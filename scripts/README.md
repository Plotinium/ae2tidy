# Scripts (Windows)

| Script | What it does |
|---|---|
| `visual-check.ps1` | Starts a development client that creates its own test world, opens the screens of the bus and of the pattern access terminals, saves screenshots in `build/visual/screenshots` and quits. |
| `visual-leftovers.ps1` | Lists processes a stopped visual check left running. Changes nothing. |
| `visual-clean.ps1` | Stops those processes. |
| `hidden.ps1` | Used by `visual-check.ps1`: runs a program on a Windows desktop that is never shown. |

```
powershell -File scripts/visual-check.ps1
```

By default the client runs on a hidden desktop, so it neither appears on your screen nor takes the focus. To
watch it, set `AE2TIDY_VISUAL_VISIBLE=1` in the environment or in a `.env.local` file in the project folder.
To see the screens with a resource pack (a dark theme for AE2, say), set `AE2TIDY_VISUAL_PACK` to the path of
its zip before running it. `AE2TIDY_VISUAL_MOD` adds one more mod jar to the client; with AE2 JEI Integration the
check also drags from JEI into an excluded slot.

For the pictures of the mod's page (1920x1080, English, no JEI):

```
powershell -File scripts/visual-check.ps1 -Gallery
```

The screenshots must be looked at: the script only fails when a check inside the client fails.
