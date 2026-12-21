# Contributing

Bug reports, Wiki corrections and pull requests are all welcome. For bigger changes, please open an
[issue](https://github.com/aknaus1/best-gear-setup/issues) first so we can agree on the approach before you
write the code.

## Running the plugin from source

You'll need JDK 11 (the [Plugin Hub](https://github.com/runelite/plugin-hub#setting-up-the-development-environment)
recommends Eclipse Temurin 11).

1. Open this folder as a Gradle project in IntelliJ IDEA, or any other IDE with Gradle support.
2. Run the `run` Gradle task (`./gradlew run`, or `gradlew.bat run` on Windows). This starts a RuneLite
   client in developer mode with the plugin loaded. You can also run the `main` method of
   `src/test/java/com/bestgearsetup/BestGearSetupPluginTest.java` with the VM option `-ea`.
3. If you log in with a Jagex account, follow RuneLite's
   [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) guide.

## Code layout

[docs/architecture.md](docs/architecture.md) describes the packages, the directions they may depend on
each other (`LayeringTest` enforces them), where new code and tests go, and the main test class for each
feature.

## Before you open a pull request

The [Build workflow](.github/workflows/build.yml) runs the first two checks below and the
[source size check](#source-size) on every pull request. It
also runs `python .github/scripts/check_plugin_manifest.py` (the Plugin Hub's checks on
`runelite-plugin.properties` and `icon.png`) and compiles `src/main` with the Plugin Hub's own standard
build file. It runs weekly against the newest RuneLite release too, because the Plugin Hub rebuilds every
plugin whenever RuneLite updates.

- `./gradlew build` compiles the plugin and runs the Java tests.
- `python -m unittest discover -s tools -p "test_*.py"` runs the data tools' offline tests (Python 3).
- If you change `LICENSE` or `THIRD_PARTY_NOTICES.md`, copy the file to `src/main/resources/META-INF/` as
  well. The Plugin Hub only ships the JAR, so those copies are what users actually get, and
  `DistributionNoticesTest` fails if they don't match.
- If you change calculator code (`src/main/java/com/bestgearsetup/calc`), run
  `python tools/reference_similarity.py` and look over anything it flags. The calculator uses the GPL-3.0
  [OSRS Wiki DPS calculator](https://github.com/weirdgloop/osrs-dps-calc) as a formula reference, but this
  plugin is BSD-2-Clause, so implement mechanics from the game's rules and the Wiki pages rather than
  translating the reference's code. Record any rule known only from the reference as reference-derived;
  attribution alone does not authorize copying its implementation. The checker can merge unrelated
  short matches and cannot prove independence. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and
  the [source-provenance review](docs/source-provenance.md).
- Note calculation changes and their sources in [COMBAT_AUDIT.md](docs/COMBAT_AUDIT.md), and add a line for each
  change under `## Unreleased` in [CHANGELOG.md](CHANGELOG.md). They move into the next version when the
  branch merges.
- Please don't add dependencies. The plugin uses the Plugin Hub's `build=standard`, which replaces
  `build.gradle` and only provides the RuneLite client, Lombok and JetBrains annotations. Anything else
  needs a `build=gradle` submission with hash verification and a slower review.
- In production Java, align outer class members at the left margin and indent their bodies
  with tabs. Keep argument lists, assignments and arithmetic compact. Leave spaces around
  logical and conditional operators. Put opening braces on the same line, as in
  `if(ready){` or `void refresh(){`. Keep short guards and simple getters on one line.
  When several types come from one package, use a wildcard import unless the explicit
  names resolve an ambiguity or enforce a dependency boundary.
- Keep the Gradle wrapper on 8.x. The Plugin Hub builds with Gradle 8.10, and Gradle 9 needs JDK 17 to run,
  while the hub and this guide use JDK 11. To update it, run
  `./gradlew wrapper --gradle-version <8.x> --distribution-type bin --gradle-distribution-sha256-sum <checksum>`
  with the checksum from [Gradle's release checksums](https://gradle.org/release-checksums/).

## Source size

CI requires fewer than **170,000 tokens** to leave room under the Plugin Hub's 200,000-token
automatic review threshold. The Hub does not publish its exact counting method. We estimate the size with
`tiktoken` and check both `o200k_base` and `cl100k_base`. Each total counts files under
`src/main/java` separately, preserving indentation and excluding comments and blank lines.

Run these commands with Python 3.12. The dependency is only for development and CI. The first
size check downloads the encoding tables and caches them locally.

```bash
python -m pip install -r .github/scripts/requirements.txt
python -B -m unittest discover -s .github/scripts -p "test_*.py"
python .github/scripts/check_source_size.py
```

## Bundled data

The monster, equipment, status-immunity and wear-requirement tables are generated from the OSRS Wiki by the
scripts in `tools/`. [docs/equipment-requirements.md](docs/equipment-requirements.md) explains what each one
contains and how to regenerate it. Downloads need `BGS_WIKI_CONTACT` set to your email address or
repository URL; the scripts put it in the User-Agent, as the
[MediaWiki API etiquette](https://www.mediawiki.org/wiki/API:Etiquette) asks. `tools/wiki_api.py` also sends
requests one at a time with `maxlag`, follows the server's retry instructions, and stops the run on an API
error rather than overwriting a cache or snapshot. After regenerating, update the retrieval dates and counts
in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) (and its `META-INF` copy).

Two tables are maintained by hand instead, so the code keeps only the rules that read them:

- `name-lists.json`: item and monster name lists and name-keyed values (weapon reach, Slayer equipment, silver
  and demonbane weapons, repair fees and so on). Each class reads its entries by name, through `Names`.
- `special-attacks.json`: the damaging special attacks, tried in order.

Names are lower case. A pattern is an exact name, or uses `*` for any text (`dragon dagger*`, `*sickle*`), and
`kraken (*)` matches `kraken` alone or with a version. New data belongs in these files rather than in code; keep
IDs that RuneLite provides as `ItemID`/`NpcID` constants in code. `NamesTest` fails if code asks for a name
the files don't have.
`NameRulesParityTest` and `SpecialAttackParityTest` compare both files with the original hand-written rules,
kept as `Legacy*` classes in the `parity` test package, over every bundled item and monster. A deliberate data change updates the
matching `Legacy*` rule in the same commit.

## Releasing

1. Merging a branch into `main` moves its `## Unreleased` lines into the newest version in `CHANGELOG.md`
   if that version is `(in progress)`. If it is already `(released …)`, the merge starts the next version as
   `(in progress)` and sets it in `runelite-plugin.properties` (`version=`, which the Plugin Hub shows) and
   `build.gradle` (the Build workflow fails if they differ).
2. To release, check for an open Plugin Hub pull request for this plugin first. If there is one, ask the
   maintainer whether to add the release to it rather than open another. Change the version's heading to
   `(released YYYY-MM-DD)` with that day's date and merge it into `main`.
3. Update `commit=` in this plugin's file in your fork of
   [runelite/plugin-hub](https://github.com/runelite/plugin-hub#updating-a-plugin) to that merge commit, and
   open the pull request (or push one commit to the open one).

## Licence

By contributing, you agree that your contributions are licensed under the repository's
[BSD 2-Clause licence](LICENSE).
