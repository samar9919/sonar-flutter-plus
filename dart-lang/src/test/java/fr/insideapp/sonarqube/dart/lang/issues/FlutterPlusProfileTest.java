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

import fr.insideapp.sonarqube.dart.lang.issues.dartanalyzer.DartAnalyzerRulesDefinition;
import org.junit.Test;
import org.sonar.api.rule.RuleKey;
import org.sonar.api.server.profile.BuiltInQualityProfilesDefinition;
import org.sonar.api.server.profile.BuiltInQualityProfilesDefinition.BuiltInQualityProfile;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class FlutterPlusProfileTest {

    private static final Path SHARED_OPTIONS = Path.of("..", "config", "analysis_options.yaml");

    private static BuiltInQualityProfilesDefinition.Context define() {
        final BuiltInQualityProfilesDefinition.Context context =
                new BuiltInQualityProfilesDefinition.Context();
        new FlutterPlusProfile().define(context);
        new DartProfile().define(context);
        return context;
    }

    private static BuiltInQualityProfile profile() {
        return define().profile("dart", FlutterPlusProfile.NAME);
    }

    private static boolean isActive(final String repository, final String key) {
        return profile().rule(RuleKey.of(repository, key)) != null;
    }

    @Test
    public void define_whenLoaded_thenItIsTheOnlyDefault() {
        assertThat(profile().isDefault()).isTrue();
        assertThat(define().profile("dart", "dartanalyzer").isDefault()).isFalse();
    }

    @Test
    public void define_whenLoaded_thenEachRuleSourceIsActive() {
        assertThat(isActive("dartanalyzer", "use_build_context_synchronously")).isTrue();
        assertThat(isActive("dartanalyzer", "dead_code")).isTrue();
        assertThat(isActive("dartanalyzer", "fallback_warning")).isTrue();
        assertThat(isActive("dartsecurity", "sql_injection")).isTrue();
        assertThat(isActive("riverpod_lint", "provider_dependencies")).isTrue();
        assertThat(isActive("flutter", "undisposed_controller")).isTrue();
        assertThat(isActive("dart", "function_cognitive_complexity")).isTrue();
    }

    @Test
    public void lints_whenListed_thenEachHasARule() {
        assertThat(FlutterPlusProfile.lints()).isNotEmpty().allMatch(DartAnalyzerRulesDefinition::isDefined);
    }

    @Test
    public void lints_whenListed_thenNoneContradictEachOther() {
        for (final List<String> pair : List.of(
                List.of("prefer_single_quotes", "prefer_double_quotes"),
                List.of("always_specify_types", "omit_local_variable_types"),
                List.of("always_use_package_imports", "prefer_relative_imports"),
                List.of("prefer_final_locals", "unnecessary_final"),
                List.of("prefer_final_in_for_each", "unnecessary_final"),
                List.of("prefer_final_parameters", "avoid_final_parameters"),
                List.of("type_annotate_public_apis", "omit_obvious_property_types"))) {
            assertThat(FlutterPlusProfile.lints().containsAll(pair)).as(pair.toString()).isFalse();
        }
    }

    @Test
    @SuppressWarnings("unchecked") // The YAML document has a fixed, known structure
    public void sharedOptions_whenRead_thenTheyEnableTheLintsOfTheProfile() throws IOException {
        try (InputStream file = Files.newInputStream(SHARED_OPTIONS)) {
            final Map<String, Map<String, List<String>>> options = new Yaml().load(file);
            assertThat(options.get("linter").get("rules")).isNotEmpty()
                    .allMatch(FlutterPlusProfile.lints()::contains);
        }
    }
}
