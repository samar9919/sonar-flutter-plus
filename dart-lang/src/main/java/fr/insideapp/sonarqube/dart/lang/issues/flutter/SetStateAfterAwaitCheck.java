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

import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.AwaitExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.BlockContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ForStatementContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.FunctionExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.IdentifierContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.IfStatementContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.LocalFunctionDeclarationContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.NonLabledStatmentContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.OnPartContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.StatementContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.SwitchStatementContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.TryStatementContext;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.ArrayList;
import java.util.List;

/**
 * Follows a function body in execution order to find the {@code setState} calls that can run after
 * an {@code await} with no {@code mounted} check in between. The boolean passed around is the state
 * of that walk: true when the widget may have been removed since it was last checked.
 */
class SetStateAfterAwaitCheck {

    private static final String MESSAGE =
            "Check \"mounted\" before this \"setState\": the widget may be gone after the \"await\".";

    private final List<FlutterFinding> findings = new ArrayList<>();

    List<FlutterFinding> check(final ParseTree functionBody) {
        walk(functionBody, false);
        return findings;
    }

    private boolean walk(final ParseTree tree, final boolean stale) {
        if (tree instanceof FunctionExpressionContext
                || tree instanceof LocalFunctionDeclarationContext) {
            walkChildren(tree, false); // Runs on its own, so it neither sees nor changes this state
            return stale;
        }
        if (tree instanceof IdentifierContext) {
            return stale && !"mounted".equals(tree.getText());
        }
        if (tree instanceof IfStatementContext statement) {
            return walkIf(statement, stale);
        }
        if (tree instanceof TryStatementContext statement) {
            return walkTry(statement, stale);
        }
        if (tree instanceof SwitchStatementContext statement) {
            return walkSwitch(statement, stale);
        }
        if (stale) {
            reportSetState(tree);
        }
        final boolean after = walkChildren(tree, stale);
        return after || tree instanceof AwaitExpressionContext || isAwaitFor(tree);
    }

    private boolean walkChildren(final ParseTree tree, final boolean stale) {
        boolean state = stale;
        for (int i = 0; i < tree.getChildCount(); i++) {
            state = walk(tree.getChild(i), state);
        }
        return state;
    }

    private void reportSetState(final ParseTree tree) {
        Invocation.of(tree)
                .filter(call -> "setState".equals(call.name()) || "this.setState".equals(call.name()))
                .ifPresent(call -> findings.add(new FlutterFinding(
                        FlutterRule.SET_STATE_AFTER_AWAIT, call.line(), MESSAGE)));
    }

    private boolean walkIf(final IfStatementContext statement, final boolean stale) {
        boolean branchState = stale;
        boolean result = false;
        int branches = 0;
        for (int i = 0; i < statement.getChildCount(); i++) {
            final ParseTree child = statement.getChild(i);
            if (child instanceof StatementContext branch) {
                branches++;
                result |= walk(branch, branchState) && !leaves(branch);
            } else {
                branchState = walk(child, branchState);
            }
        }
        return branches > 1 ? result : result || branchState;
    }

    private boolean walkTry(final TryStatementContext statement, final boolean stale) {
        if (statement.block() == null) {
            return stale;
        }
        // The exception can come from any await of the block, before a later mounted check
        final boolean staleOnError = stale || containsAwait(statement.block());
        boolean result = walk(statement.block(), stale) && !leaves(statement.block());
        for (final OnPartContext handler : statement.onPart()) {
            result |= walk(handler, staleOnError) && !leaves(handler.block());
        }
        if (statement.finallyPart() == null) {
            return result;
        }
        final boolean afterFinally =
                walk(statement.finallyPart(), staleOnError || containsAwait(statement));
        return afterFinally && (result || containsAwait(statement.finallyPart()));
    }

    private boolean walkSwitch(final SwitchStatementContext statement, final boolean stale) {
        final boolean start = statement.expression() == null
                ? stale : walk(statement.expression(), stale);
        boolean result = start;
        for (final ParseTree switchCase : statement.switchCase()) {
            result |= walk(switchCase, start);
        }
        return statement.defaultCase() == null
                ? result : walk(statement.defaultCase(), start) || result;
    }

    private static boolean isAwaitFor(final ParseTree tree) {
        return tree instanceof ForStatementContext && "await".equals(tree.getChild(0).getText());
    }

    private static boolean containsAwait(final ParseTree tree) {
        if (tree instanceof AwaitExpressionContext || isAwaitFor(tree)) {
            return true;
        }
        if (tree instanceof FunctionExpressionContext
                || tree instanceof LocalFunctionDeclarationContext) {
            return false;
        }
        for (int i = 0; i < tree.getChildCount(); i++) {
            if (containsAwait(tree.getChild(i))) {
                return true;
            }
        }
        return false;
    }

    /** Whether the code after this statement or block is not reached through it. */
    private static boolean leaves(final ParseTree tree) {
        if (tree instanceof BlockContext block) {
            final List<StatementContext> statements =
                    block.statements() == null ? List.of() : block.statements().statement();
            return !statements.isEmpty() && leaves(statements.get(statements.size() - 1));
        }
        if (!(tree instanceof StatementContext statement) || statement.nonLabledStatment() == null) {
            return false;
        }
        final NonLabledStatmentContext inner = statement.nonLabledStatment();
        return inner.returnStatement() != null || inner.rethrowStatment() != null
                || inner.breakStatement() != null || inner.continueStatement() != null
                || inner.expressionStatement() != null && inner.getText().startsWith("throw")
                || inner.block() != null && leaves(inner.block());
    }
}
