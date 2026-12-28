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

import org.sonar.api.issue.impact.Severity;
import org.sonar.api.issue.impact.SoftwareQuality;
import org.sonar.api.rule.RuleKey;
import org.sonar.api.rules.CleanCodeAttribute;
import org.sonar.api.rules.RuleType;

/** The Flutter rules, with the metadata SonarQube needs in both Standard and MQR mode. */
public enum FlutterRule {

    UNDISPOSED_CONTROLLER("undisposed_controller",
            "Controllers and focus nodes created by a State should be disposed",
            RuleType.BUG, "CRITICAL", CleanCodeAttribute.COMPLETE,
            SoftwareQuality.RELIABILITY, Severity.HIGH, "5min"),

    SET_STATE_AFTER_AWAIT("set_state_after_await",
            "\"setState\" should not be called after an \"await\" without checking \"mounted\"",
            RuleType.BUG, "MAJOR", CleanCodeAttribute.LOGICAL,
            SoftwareQuality.RELIABILITY, Severity.MEDIUM, "5min"),

    ASYNC_SOURCE_CREATED_IN_BUILDER("async_source_created_in_builder",
            "Futures and streams should not be created in the arguments of a builder widget",
            RuleType.BUG, "MAJOR", CleanCodeAttribute.EFFICIENT,
            SoftwareQuality.RELIABILITY, Severity.MEDIUM, "10min"),

    NESTED_SHRINK_WRAP("nested_shrink_wrap",
            "\"shrinkWrap\" should not be used on a list nested in another scrollable",
            RuleType.CODE_SMELL, "MAJOR", CleanCodeAttribute.EFFICIENT,
            SoftwareQuality.MAINTAINABILITY, Severity.MEDIUM, "15min"),

    LARGE_BUILD_METHOD("large_build_method",
            "\"build\" methods should not be too long",
            RuleType.CODE_SMELL, "MAJOR", CleanCodeAttribute.FOCUSED,
            SoftwareQuality.MAINTAINABILITY, Severity.MEDIUM, "20min");

    private final String key;
    private final String title;
    private final RuleType type;
    private final String severity;
    private final CleanCodeAttribute attribute;
    private final SoftwareQuality quality;
    private final Severity impact;
    private final String debt;

    FlutterRule(final String key, final String title, final RuleType type, final String severity,
                final CleanCodeAttribute attribute, final SoftwareQuality quality,
                final Severity impact, final String debt) {
        this.key = key;
        this.title = title;
        this.type = type;
        this.severity = severity;
        this.attribute = attribute;
        this.quality = quality;
        this.impact = impact;
        this.debt = debt;
    }

    public String key() {
        return key;
    }

    public RuleKey ruleKey() {
        return RuleKey.of(FlutterRulesDefinition.REPOSITORY_KEY, key);
    }

    String title() {
        return title;
    }

    RuleType type() {
        return type;
    }

    String severity() {
        return severity;
    }

    CleanCodeAttribute attribute() {
        return attribute;
    }

    SoftwareQuality quality() {
        return quality;
    }

    Severity impact() {
        return impact;
    }

    String debt() {
        return debt;
    }
}
