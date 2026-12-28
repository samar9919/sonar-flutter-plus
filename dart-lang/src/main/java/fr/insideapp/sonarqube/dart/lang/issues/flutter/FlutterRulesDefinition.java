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

import fr.insideapp.sonarqube.dart.lang.Dart;
import org.sonar.api.server.rule.RuleParamType;
import org.sonar.api.server.rule.RulesDefinition;

/** Declares the rules that look at how Flutter widgets and states are used. */
public class FlutterRulesDefinition implements RulesDefinition {

    public static final String REPOSITORY_KEY = "flutter";
    public static final String REPOSITORY_NAME = "Flutter";
    public static final String MAX_LINES_PARAM = "maxLines";
    public static final int DEFAULT_MAX_LINES = 100;

    @Override
    public void define(final Context context) {
        final NewRepository repository =
                context.createRepository(REPOSITORY_KEY, Dart.KEY).setName(REPOSITORY_NAME);
        for (final FlutterRule rule : FlutterRule.values()) {
            createRule(repository, rule);
        }
        repository.rule(FlutterRule.LARGE_BUILD_METHOD.key())
                .createParam(MAX_LINES_PARAM)
                .setName("Maximum lines")
                .setDescription("The maximum number of lines of a build method.")
                .setType(RuleParamType.INTEGER)
                .setDefaultValue(String.valueOf(DEFAULT_MAX_LINES));
        repository.done();
    }

    private void createRule(final NewRepository repository, final FlutterRule rule) {
        final NewRule newRule = repository.createRule(rule.key())
                .setName(rule.title())
                .setType(rule.type())
                .setSeverity(rule.severity())
                .setCleanCodeAttribute(rule.attribute())
                .addDefaultImpact(rule.quality(), rule.impact())
                .setTags("flutter")
                .setActivatedByDefault(true)
                .setHtmlDescription(getClass().getResource("/flutter/" + rule.key() + ".html"));
        newRule.setDebtRemediationFunction(
                newRule.debtRemediationFunctions().constantPerIssue(rule.debt()));
    }
}
