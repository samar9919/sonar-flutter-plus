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
package fr.insideapp.sonarqube.dart.lang.issues.flutter;

import org.junit.Test;
import org.sonar.api.server.rule.RulesDefinition;

import static org.assertj.core.api.Assertions.assertThat;

public class FlutterRulesDefinitionTest {

    @Test
    public void define_whenLoaded_thenEveryRuleIsComplete() {
        final RulesDefinition.Context context = new RulesDefinition.Context();
        new FlutterRulesDefinition().define(context);

        final RulesDefinition.Repository repository = context.repository("flutter");
        assertThat(repository.language()).isEqualTo("dart");
        assertThat(repository.rules()).hasSize(FlutterRule.values().length).allSatisfy(rule -> {
            assertThat(rule.htmlDescription()).contains("Noncompliant", "Compliant");
            assertThat(rule.defaultImpacts()).hasSize(1);
            assertThat(rule.cleanCodeAttribute()).isNotNull();
        });
        assertThat(repository.rule("large_build_method").param("maxLines").defaultValue()).isEqualTo("100");
    }
}
