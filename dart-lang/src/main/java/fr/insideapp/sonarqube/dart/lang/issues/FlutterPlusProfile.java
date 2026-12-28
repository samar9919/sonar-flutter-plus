/*
 * Sonar Flutter Plus - Enables analysis of Dart and Flutter projects into SonarQube.
 * Copyright © 2026 Sonar Flutter Plus contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package fr.insideapp.sonarqube.dart.lang.issues;

import fr.insideapp.sonarqube.dart.lang.Dart;
import fr.insideapp.sonarqube.dart.lang.issues.dartanalyzer.DartAnalyzerRulesDefinition;
import fr.insideapp.sonarqube.dart.lang.issues.flutter.FlutterRule;
import fr.insideapp.sonarqube.dart.lang.issues.flutter.FlutterRulesDefinition;
import fr.insideapp.sonarqube.dart.lang.issues.riverpod.RiverpodLintRulesDefinition;
import fr.insideapp.sonarqube.dart.lang.issues.security.DartSecurityRulesDefinition;
import fr.insideapp.sonarqube.dart.lang.issues.security.DartSecurityScanner;
import org.sonar.api.server.profile.BuiltInQualityProfilesDefinition;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The default profile. Unlike the "dartanalyzer" profile, which activates nearly every lint
 * including pairs that contradict each other, it holds the lints the Dart and Flutter teams
 * recommend, the lints and warnings that find likely bugs, and the rules of this plugin.
 */
public class FlutterPlusProfile implements BuiltInQualityProfilesDefinition {

    public static final String NAME = "Flutter Plus";
    private static final String LINTS_FILE = "/profiles/flutter-plus.txt";
    private static final String ANALYZER_WARNINGS_FILE = "/dartanalyzer/analyzer-rules.json";
    private static final List<String> FALLBACK_RULES = List.of("fallback_hint", "fallback_warning");

    @Override
    public void define(final Context context) {
        final NewBuiltInQualityProfile profile =
                context.createBuiltInQualityProfile(NAME, Dart.KEY);
        profile.setDefault(true);
        activate(profile, DartAnalyzerRulesDefinition.REPOSITORY_KEY, analyzerRules());
        activate(profile, RiverpodLintRulesDefinition.REPOSITORY_KEY,
                activeRules(RiverpodLintRulesDefinition.RULES_FILE));
        activate(profile, DartSecurityRulesDefinition.REPOSITORY_KEY,
                Set.of(DartSecurityScanner.RULE_KEYS));
        activate(profile, DartSecurityRulesDefinition.REPOSITORY_KEY,
                Set.of(DartSecurityScanner.VULNERABILITY_RULE_KEYS));
        for (final FlutterRule rule : FlutterRule.values()) {
            profile.activateRule(FlutterRulesDefinition.REPOSITORY_KEY, rule.key());
        }
        profile.activateRule(DartLanguageRulesDefinition.REPOSITORY_KEY,
                DartLanguageRulesDefinition.COGNITIVE_COMPLEXITY);
        profile.done();
    }

    private static void activate(final NewBuiltInQualityProfile profile, final String repository,
                                 final Set<String> keys) {
        keys.forEach(key -> profile.activateRule(repository, key));
    }

    private static Set<String> analyzerRules() {
        final Set<String> keys = new LinkedHashSet<>(lints());
        keys.addAll(activeRules(ANALYZER_WARNINGS_FILE));
        keys.addAll(FALLBACK_RULES);
        return keys;
    }

    /** The analyzer rules listed for this profile, without its warnings and hints. */
    static Set<String> lints() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(FlutterPlusProfile.class.getResourceAsStream(LINTS_FILE)),
                StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + LINTS_FILE, e);
        }
    }

    private static Set<String> activeRules(final String file) {
        try {
            return new RepositoryRuleParser().parse(List.of(file)).stream()
                    .filter(rule -> rule.active)
                    .map(rule -> rule.key)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + file, e);
        }
    }
}
