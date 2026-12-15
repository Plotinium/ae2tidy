# AE2 Tidy

An unofficial addon for [Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2)
(Minecraft 1.21.1, NeoForge).

Small quality-of-life improvements that make Applied Energistics 2 easier to live with.

It adds the **ME Inventory Storage Bus**: a cable part that remembers what goes into the chest it faces, and
then only lets those things in. No more one bus per few item types to keep a modded chest sorted.

It also adds tools to the **pattern access terminals** of AE2 and ExtendedAE: a search that finds words in any
order, a view with only the matching patterns, and a view with only the patterns that no longer work.

How to use it: [GUIDE.md](GUIDE.md).

## Status

Beta: not yet tried on a dedicated server. Tested on NeoForge 21.1.266 with AE2 19.2.19, with automated tests and a visual
check (also with the AE2 Blackout resource pack). The pattern terminal tools are checked on AE2's terminal and on
ExtendedAE 2.2.44; the wireless terminals have no test of their own. Chemicals of Applied Mekanistics have no automated test.

## Building

Java 21 is required.

```
./gradlew build                                  # the jar, in build/libs
./gradlew runGameTestServer                      # in-game tests
./gradlew runGameTestServer -Pchemicals          # chemical tests, with Mekanism and Applied Mekanistics
./gradlew runGameTestServer -Pextendedae         # the same tests with ExtendedAE installed
```

Visual check (Windows), see [scripts/README.md](scripts/README.md):

```
powershell -File scripts/visual-check.ps1
```

## License

Code: LGPL 3.0 with [additional terms](LICENSE-ADDITIONAL-TERMS.md). Textures and models: CC BY-NC-SA 3.0.

AE2 Tidy by Plotinium. It contains code and art adapted from Applied Energistics 2, see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
