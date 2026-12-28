# Sonar Flutter Plus

A free plugin that lets a self-hosted **SonarQube Community Build** analyze Dart and Flutter code.

It is a fork of [sonar-flutter](https://github.com/insideapp-fr/sonar-flutter) by inside|app, started from version 0.7.0. The Dart parser, the metrics, the report imports and most rules are their work. This is an independent project: it is not supported by inside|app or by SonarSource.

## What this fork adds

- **A default profile without contradictions.** "Flutter Plus" holds the lints the Dart and Flutter teams recommend, plus the ones that find likely bugs. The original profile turns on nearly every lint, including pairs such as `prefer_single_quotes` and `prefer_double_quotes`. It is still there, under the name `dartanalyzer`.
- **Five Flutter rules**, listed below.
- **A quality gate script**, because a SonarQube plugin cannot ship a gate.
- **A Docker setup** and an [example project](example).

| Flutter rule | Finds | Type |
|---|---|---|
| `undisposed_controller` | A controller or focus node a `State` creates and never disposes | Bug |
| `set_state_after_await` | `setState` after an `await` without a `mounted` check | Bug |
| `async_source_created_in_builder` | A `FutureBuilder` or `StreamBuilder` that starts its work again on every rebuild | Bug |
| `nested_shrink_wrap` | A `shrinkWrap` list inside another vertical scrollable | Code smell |
| `large_build_method` | A `build` method longer than `maxLines` (default 100) | Code smell |

They look at one file at a time and do not resolve types, so a class that extends your own base state class is not checked. To suppress a finding, end the line with `// NOSONAR` or `// ignore: <rule>`.

It also has everything from the original: Dart analyzer lints and warnings, `riverpod_lint` rules, 11 security rules, size, complexity, test and coverage import.

## Requirements

- SonarQube Community Build 25.10 or later. Tested with 26.1 and 26.12.
- Flutter or Dart, and [sonar-scanner](https://docs.sonarsource.com/sonarqube-community-build/analyzing-source-code/scanners/sonarscanner/), on the machine that runs the analysis.

SonarQube Developer Edition and higher already analyze Dart. Use this plugin with the Community Build.

## Install

This plugin **replaces** the original one. Never keep both jars: they have the same plugin key.

### Without Docker

1. Download the jar from the [releases](https://github.com/samar9919/sonar-flutter-plus/releases) page and compare its checksum with `SHA256SUMS`.
2. Remove any `sonar-flutter-plugin-*.jar` from `$SONARQUBE_HOME/extensions/plugins`.
3. Copy the new jar to that folder and restart SonarQube.
4. Check that **Administration > Marketplace > Installed** lists "Flutter Plus".

### With Docker

Create `docker/.env`:

```properties
POSTGRES_PASSWORD=choose-a-password
PLUGIN_URL=https://github.com/samar9919/sonar-flutter-plus/releases/download/v1.0.0/sonar-flutter-plus-plugin-1.0.0.jar
PLUGIN_SHA256=the-checksum-from-SHA256SUMS
```

Then start SonarQube on http://localhost:9000:

```console
docker compose -f docker/compose.yaml up -d --build
```

On Linux, SonarQube also needs `vm.max_map_count` to be [at least 524288](https://docs.sonarsource.com/sonarqube-community-build/server-installation/pre-installation/linux/).

If you already run SonarQube in Docker with a volume on `/opt/sonarqube/extensions`, copy the jar into the `plugins` folder of that volume instead.

## Set up a project

1. Copy [`example/sonar-project.properties`](example/sonar-project.properties) to your project and change the key and name.
2. Copy [`config/analysis_options.yaml`](config/analysis_options.yaml) to your project, or add its lints to your own file. **A rule that is on in SonarQube finds nothing if the analyzer does not have the lint on.**
3. Run the analysis:

```console
flutter pub get
dart analyze --format=machine . > analysis.output
flutter test --machine --coverage > tests.output
sonar-scanner
```

`dart analyze` exits with an error when it finds issues, which is normal here. Do not ignore the exit status of `flutter test`: a failing test should fail your build.

The paths in `analysis.output` and `tests.output` are absolute. Run these commands and the scanner on the same path, or correct the paths in both files. In GitHub Actions, steps of one job share the same path:

```yaml
- uses: actions/checkout@v7
  with:
    fetch-depth: 0 # SonarQube needs the history to recognize new code
- run: flutter pub get
- run: dart analyze --format=machine . > analysis.output || true
- run: flutter test --machine --coverage > tests.output
- run: sonar-scanner -Dsonar.qualitygate.wait=true
  env:
    SONAR_HOST_URL: ${{ vars.SONAR_HOST_URL }}
    SONAR_TOKEN: ${{ secrets.SONAR_TOKEN }}
```

### Projects with local packages

List the `lib` folder of each package in `sonar.sources`. `flutter test` in the root only runs the tests of the root, so run it in each package as well, and merge the `lcov.info` files into one. The paths in the merged file must start at the root of the project.

## Quality gate

The script creates a gate named "Flutter", or updates it. It needs Python 3 and the token of a user who may administer quality gates.

```console
export SONAR_TOKEN=your-token
python scripts/quality_gate.py --url http://localhost:9000 --project my_project_key
```

In PowerShell, set the token with `$env:SONAR_TOKEN = "your-token"`.

| Condition on new code | Default | Option |
|---|---|---|
| Issues | none | |
| Security hotspots reviewed | 100% | |
| Coverage | at least 80% | `--coverage` |
| Duplicated lines | at most 3% | `--duplication` |

For a project with few tests, start with a lower `--coverage` and raise it later.

## Move from the original plugin

1. Back up the database and the old jar.
2. Replace the jar and restart. Rule keys are the same, so existing issues keep their history.
3. In **Quality Profiles**, set "Flutter Plus" as the default for Dart. SonarQube keeps `dartanalyzer` as the default on a server that already had it, and the Flutter rules are not in that profile.
4. Projects with their own profile keep it. Activate the Flutter rules there if you want them.

To go back, restore the old jar and the database backup.

## Options

Set these in `sonar-project.properties`, in the SonarQube UI, or with `-D`.

| Name | Default | Description |
|---|---|---|
| `sonar.dart.analyzer.mode` | `DETECT` | `DETECT`, `DART` or `FLUTTER` run the analyzer during the scan. `MANUAL` reads an existing report. `DARTANALYZER` is for old Dart versions. |
| `sonar.dart.analyzer.report.path` | | The report to read. Required with `MANUAL`. |
| `sonar.dart.analyzer.report.mode` | `DETECT` | `MACHINE` for `dart analyze --format=machine`, `LEGACY` for the output meant for people. |
| `sonar.dart.analyzer.options.override` | `true` | `true` replaces your `analysis_options.yaml` during the scan with one that turns on all lints. It has no effect with `MANUAL`. |
| `sonar.flutter.tests.reportPath` | `tests.output` | Test report, or several separated by commas. |
| `sonar.flutter.coverage.reportPath` | `coverage/lcov.info` | Coverage report in LCOV format. |

To record [riverpod_lint](https://pub.dev/packages/riverpod_lint) findings, enable it in your `analysis_options.yaml` and set `sonar.dart.analyzer.options.override=false`.

## Problems

| Symptom | Cause |
|---|---|
| SonarQube does not start and says two plugins have the same key | The original jar is still in `extensions/plugins`. |
| The log says "File not included in SonarQube" | The paths in `analysis.output` are not the paths the scanner sees, or the file is excluded. For `tests.output`, the message is "Unable to find test file". |
| No analyzer issues | The lints are not on in `analysis_options.yaml`, or `sonar.dart.analyzer.report.mode` does not match the report. |
| Issues of the rule `fallback_warning` | The analyzer reported a code this version has no rule for. |
| The "Dart sensor" is slow | The Dart grammar is expensive to parse for large widget trees. Exclude generated files. |

## Develop

You need JDK 17, Maven 3.8 or later, and Python 3.

```console
mvn verify
mvn com.mycila:license-maven-plugin:4.1:check
python -m unittest discover -s scripts
```

To release, add the version to [CHANGELOG.md](CHANGELOG.md) and push a tag such as `v1.0.0`. GitHub Actions builds the jar and publishes it with its checksum.

See [CONTRIBUTING.md](CONTRIBUTING.md) for how to update the rules.

## License

[GNU LGPL v3](LICENSE.md), like the original. Copyright © 2020 inside|app, and © 2026 Sonar Flutter Plus contributors for the files that say so.

SonarQube is a trademark of SonarSource. Flutter and Dart are trademarks of Google.
