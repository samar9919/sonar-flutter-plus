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

import fr.insideapp.sonarqube.dart.lang.antlr.AntlrContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.sonar.api.batch.fs.InputFile;
import org.sonar.api.batch.rule.ActiveRule;
import org.sonar.api.batch.sensor.SensorContext;
import org.sonar.api.batch.sensor.issue.NewIssue;

/** Records the findings of the active Flutter rules as SonarQube issues. */
public class FlutterRulesReporter {

    private static final Logger LOGGER = LoggerFactory.getLogger(FlutterRulesReporter.class);

    private final SensorContext sensorContext;
    private final FlutterRulesScanner scanner;

    public FlutterRulesReporter(final SensorContext sensorContext) {
        this.sensorContext = sensorContext;
        this.scanner = new FlutterRulesScanner(maxBuildLines(sensorContext));
    }

    public void report(final AntlrContext antlrContext) {
        for (final FlutterFinding finding
                : scanner.scan(antlrContext.getRoot(), antlrContext.getStream())) {
            if (sensorContext.activeRules().find(finding.rule().ruleKey()) != null) {
                save(antlrContext.getFile(), finding);
            }
        }
    }

    private void save(final InputFile file, final FlutterFinding finding) {
        final NewIssue issue = sensorContext.newIssue().forRule(finding.rule().ruleKey());
        issue.at(issue.newLocation()
                .on(file)
                .at(file.selectLine(finding.line()))
                .message(finding.message()));
        issue.save();
    }

    private static int maxBuildLines(final SensorContext context) {
        final ActiveRule rule =
                context.activeRules().find(FlutterRule.LARGE_BUILD_METHOD.ruleKey());
        final String value = rule == null ? null : rule.param(FlutterRulesDefinition.MAX_LINES_PARAM);
        if (value == null) {
            return FlutterRulesDefinition.DEFAULT_MAX_LINES;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            LOGGER.warn("'{}' is not a valid maximum for {}, using {}", value,
                    FlutterRule.LARGE_BUILD_METHOD.key(), FlutterRulesDefinition.DEFAULT_MAX_LINES);
            return FlutterRulesDefinition.DEFAULT_MAX_LINES;
        }
    }
}
