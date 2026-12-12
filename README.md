# AE2 Tidy

An addon for [Applied Energistics 2](https://github.com/AppliedEnergistics/Applied-Energistics-2)
(Minecraft 1.21.1, NeoForge).

It adds the **ME Inventory Storage Bus**: a cable part that remembers what goes into the chest it faces, and
then only lets those things in. No more one bus per few item types to keep a modded chest sorted.

How to use it: [GUIDE.md](GUIDE.md).

## Status

In development, not released. Tested on NeoForge 21.1.266 with AE2 19.2.19, with automated tests and a visual
check (also with the AE2 Blackout resource pack). Chemicals of Applied Mekanistics have no automated test.

## Building

Java 21 is required.

```
./gradlew build                                  # the jar, in build/libs
./gradlew runGameTestServer                      # in-game tests
./gradlew runGameTestServer -Pchemicals          # chemical tests, with Mekanism and Applied Mekanistics
```

Visual check (Windows), see [scripts/README.md](scripts/README.md):

```
powershell -File scripts/visual-check.ps1
```

## License

Code: LGPL 3.0 with [additional terms](LICENSE-ADDITIONAL-TERMS.md). Textures and models: CC BY-NC-SA 3.0.

AE2 Tidy by Plotinium. It contains code and art adapted from Applied Energistics 2.
