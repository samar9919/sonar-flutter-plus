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

import fr.insideapp.sonarqube.dart.lang.DartSensor;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.sonar.api.batch.fs.internal.TestInputFileBuilder;
import org.sonar.api.batch.rule.internal.ActiveRulesBuilder;
import org.sonar.api.batch.rule.internal.NewActiveRule;
import org.sonar.api.batch.sensor.internal.SensorContextTester;
import org.sonar.api.batch.sensor.issue.Issue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

public class FlutterRulesReporterTest {

    private static final String SOURCE = "class W extends StatelessWidget {\n"
            + "  Widget build(BuildContext context) {\n    return FutureBuilder(future: f());\n  }\n}\n";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private SensorContextTester run(final NewActiveRule... rules) throws IOException {
        final SensorContextTester context = SensorContextTester.create(folder.getRoot());
        context.fileSystem().setEncoding(StandardCharsets.UTF_8);
        context.fileSystem().add(TestInputFileBuilder.create("p", "lib/w.dart")
                .setLanguage("dart").setCharset(StandardCharsets.UTF_8).setContents(SOURCE).build());
        final ActiveRulesBuilder active = new ActiveRulesBuilder();
        for (final NewActiveRule rule : rules) {
            active.addRule(rule);
        }
        context.setActiveRules(active.build());
        new DartSensor().execute(context);
        return context;
    }

    private static NewActiveRule buildRule(final String maxLines) {
        return new NewActiveRule.Builder().setRuleKey(FlutterRule.LARGE_BUILD_METHOD.ruleKey())
                .setParam(FlutterRulesDefinition.MAX_LINES_PARAM, maxLines).build();
    }

    @Test
    public void report_whenRuleIsActive_thenIssueIsSavedOnTheLine() throws IOException {
        final SensorContextTester context = run(new NewActiveRule.Builder()
                .setRuleKey(FlutterRule.ASYNC_SOURCE_CREATED_IN_BUILDER.ruleKey()).build());

        assertThat(context.allIssues()).hasSize(1);
        final Issue issue = context.allIssues().iterator().next();
        assertThat(issue.ruleKey().toString()).isEqualTo("flutter:async_source_created_in_builder");
        assertThat(issue.primaryLocation().textRange().start().line()).isEqualTo(3);
    }

    @Test
    public void report_whenRuleIsInactive_thenNoIssue() throws IOException {
        assertThat(run().allIssues()).isEmpty();
    }

    @Test
    public void report_whenMaximumIsConfigured_thenItIsUsed() throws IOException {
        assertThat(run(buildRule("2")).allIssues()).hasSize(1);
        assertThat(run(buildRule("3")).allIssues()).isEmpty();
    }

    @Test
    public void report_whenMaximumIsNotANumber_thenDefaultIsUsed() throws IOException {
        assertThat(run(buildRule("many")).allIssues()).isEmpty();
    }
}
