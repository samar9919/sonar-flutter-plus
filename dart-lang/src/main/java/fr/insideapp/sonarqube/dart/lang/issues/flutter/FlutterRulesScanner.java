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

import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Lexer;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ClassDefinitionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ClassMemberDefinitionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.FunctionSignatureContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.NamedArgumentContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.PostfixExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.SelectorContext;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/** Runs the Flutter rules on the parse tree of one file. */
public class FlutterRulesScanner {

    private static final Pattern STATE_CLASS = Pattern.compile("(\\w+\\.)?(Consumer)?State<.*>");
    private static final Set<String> SCROLLABLES =
            Set.of("CustomScrollView", "GridView", "ListView", "SingleChildScrollView");
    private static final Map<String, String> ASYNC_BUILDERS =
            Map.of("FutureBuilder", "future", "StreamBuilder", "stream");

    private final int maxBuildLines;

    public FlutterRulesScanner(final int maxBuildLines) {
        this.maxBuildLines = maxBuildLines;
    }

    public List<FlutterFinding> scan(final ParseTree root, final CommonTokenStream stream) {
        final List<FlutterFinding> findings = new ArrayList<>();
        visit(root, stream, false, findings);
        final Set<Integer> suppressed = suppressedLines(stream);
        findings.removeIf(finding -> suppressed.contains(finding.line()));
        findings.sort(Comparator.comparingInt(FlutterFinding::line));
        return findings;
    }

    private void visit(final ParseTree tree, final CommonTokenStream stream,
                       final boolean inVerticalScrollable, final List<FlutterFinding> findings) {
        if (tree instanceof ClassDefinitionContext definition && isState(definition)) {
            findings.addAll(new UndisposedControllerCheck(stream).check(definition));
            definition.classMemberDefinition().stream()
                    .map(ClassMemberDefinitionContext::functionBody)
                    .filter(Objects::nonNull)
                    .forEach(body -> findings.addAll(new SetStateAfterAwaitCheck().check(body)));
        }
        if (tree instanceof ClassMemberDefinitionContext member) {
            checkBuildLength(member).ifPresent(findings::add);
        }
        final Optional<Invocation> invocation = Invocation.of(tree);
        invocation.flatMap(FlutterRulesScanner::checkAsyncSource).ifPresent(findings::add);
        final boolean vertical = invocation.filter(FlutterRulesScanner::isVerticalScrollable).isPresent();
        if (vertical && inVerticalScrollable && invocation.get().hasArgument("shrinkWrap", "true")) {
            findings.add(new FlutterFinding(FlutterRule.NESTED_SHRINK_WRAP, invocation.get().line(),
                    "Use slivers instead of \"shrinkWrap\": this nested list builds all its items at once."));
        }
        for (int i = 0; i < tree.getChildCount(); i++) {
            visit(tree.getChild(i), stream, inVerticalScrollable || vertical, findings);
        }
    }

    private static boolean isState(final ClassDefinitionContext definition) {
        return definition.superclass() != null && definition.superclass().dtype() != null
                && STATE_CLASS.matcher(definition.superclass().dtype().getText()).matches();
    }

    private static boolean isVerticalScrollable(final Invocation invocation) {
        return SCROLLABLES.contains(invocation.className())
                && !invocation.hasArgument("scrollDirection", "Axis.horizontal");
    }

    private Optional<FlutterFinding> checkBuildLength(final ClassMemberDefinitionContext member) {
        if (member.functionBody() == null || member.methodSignature() == null
                || !isBuild(member.methodSignature().functionSignature())) {
            return Optional.empty();
        }
        final int line = member.methodSignature().functionSignature().identifier().getStart().getLine();
        final int length = member.getStop().getLine() - line + 1;
        return length <= maxBuildLines
                ? Optional.empty()
                : Optional.of(new FlutterFinding(FlutterRule.LARGE_BUILD_METHOD, line, String.format(
                        "Split this \"build\" method into smaller widgets: it has %d lines, the maximum is %d.",
                        length, maxBuildLines)));
    }

    private static boolean isBuild(final FunctionSignatureContext signature) {
        return signature != null && signature.identifier() != null
                && "build".equals(signature.identifier().getText())
                && signature.formalParameterPart() != null
                && signature.formalParameterPart().getText().contains("BuildContext");
    }

    private static Optional<FlutterFinding> checkAsyncSource(final Invocation invocation) {
        final String label = ASYNC_BUILDERS.get(invocation.className());
        if (label == null) {
            return Optional.empty();
        }
        return invocation.argument(label)
                .filter(argument -> isCall(argument.expression()))
                .map(argument -> asyncSourceFinding(argument, label));
    }

    private static FlutterFinding asyncSourceFinding(final NamedArgumentContext argument,
                                                     final String label) {
        return new FlutterFinding(FlutterRule.ASYNC_SOURCE_CREATED_IN_BUILDER,
                argument.getStart().getLine(), String.format(
                "Create this %s once, for example in \"initState\": here it restarts on every rebuild.",
                label));
    }

    /** Whether the whole expression is one chain that ends with a call. */
    private static boolean isCall(final ParseTree expression) {
        ParseTree current = expression;
        while (!(current instanceof PostfixExpressionContext) && current.getChildCount() == 1) {
            current = current.getChild(0);
        }
        if (!(current instanceof PostfixExpressionContext postfix) || postfix.selector().isEmpty()) {
            return false;
        }
        final List<SelectorContext> selectors = postfix.selector();
        return selectors.get(selectors.size() - 1).argumentPart() != null;
    }

    /** Lines with a trailing NOSONAR or "ignore:" comment, as for the Dart security rules. */
    private static Set<Integer> suppressedLines(final CommonTokenStream stream) {
        final Set<Integer> lines = new HashSet<>();
        for (final Token token : stream.getTokens()) {
            if (token.getType() == Dart2Lexer.SINGLE_LINE_COMMENT
                    && (token.getText().contains("NOSONAR")
                    || token.getText().matches("//\\s*ignore:.*"))) {
                lines.add(token.getLine());
            }
        }
        return lines;
    }
}
