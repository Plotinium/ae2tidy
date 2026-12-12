# Contributing

## Reporting a problem

Open an issue with the bug template. It needs the versions of Minecraft, NeoForge, AE2 and AE2 Tidy, the steps
to reproduce it, and `latest.log` or the crash report.

## Proposing a change

Open an issue first if the change is large or changes how the bus behaves. Then fork and open a pull request.
Please propose your change here before publishing a version of your own.

By contributing you agree that your work is released under the licenses of this repository.

## Rules

- The repository is in English: code, comments, documents and commit messages.
- Dependencies come from Maven repositories, never from local paths.
- A test that asserts "nothing happens" also asserts, in the same test and on a different object, that the
  normal case does happen.
- Before opening a pull request, `./gradlew build runGameTestServer` passes, and also
  `./gradlew runGameTestServer -Pchemicals` if you touched storage or memory code.
