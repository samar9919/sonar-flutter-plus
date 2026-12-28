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

import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ClassDefinitionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ClassMemberDefinitionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.DeclarationContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.InitializedIdentifierContext;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Finds the controllers a State class creates and never disposes. A controller received from
 * elsewhere is not owned by the state, so only fields the class itself assigns are looked at.
 */
class UndisposedControllerCheck {

    private static final Set<String> DISPOSABLE_TYPES = Set.of(
            "AnimationController", "DraggableScrollableController", "FixedExtentScrollController",
            "FocusNode", "FocusScopeNode", "PageController", "ScrollController", "SearchController",
            "TabController", "TextEditingController", "TransformationController");
    private static final Set<String> MEMBER_ACCESS = Set.of(".", "?.", "!", "..", "?..");

    private final TokenStream stream;

    UndisposedControllerCheck(final TokenStream stream) {
        this.stream = stream;
    }

    List<FlutterFinding> check(final ClassDefinitionContext stateClass) {
        final List<FlutterFinding> findings = new ArrayList<>();
        for (final ClassMemberDefinitionContext member : stateClass.classMemberDefinition()) {
            final DeclarationContext declaration = member.declaration();
            if (declaration == null || declaration.initializedIdentifierList() == null) {
                continue;
            }
            for (final InitializedIdentifierContext field
                    : declaration.initializedIdentifierList().initializedIdentifier()) {
                if (field.identifier() != null && isOwned(stateClass, field)
                        && !isDisposed(stateClass, field.identifier().getText())) {
                    findings.add(finding(field));
                }
            }
        }
        return findings;
    }

    private static FlutterFinding finding(final InitializedIdentifierContext field) {
        return new FlutterFinding(FlutterRule.UNDISPOSED_CONTROLLER, field.getStart().getLine(),
                String.format("Dispose \"%s\" in the \"dispose\" method of this state.",
                        field.identifier().getText()));
    }

    private static boolean isOwned(final ClassDefinitionContext stateClass,
                                   final InitializedIdentifierContext field) {
        return createsController(field.expression())
                || isAssignedController(stateClass, field.identifier().getText());
    }

    private static boolean isAssignedController(final ParseTree tree, final String field) {
        if (tree instanceof ExpressionContext assignment && assignment.assignableExpression() != null
                && createsController(assignment.expression())) {
            final String target = assignment.assignableExpression().getText();
            if (target.equals(field) || target.equals("this." + field)) {
                return true;
            }
        }
        for (int i = 0; i < tree.getChildCount(); i++) {
            if (isAssignedController(tree.getChild(i), field)) {
                return true;
            }
        }
        return false;
    }

    private static boolean createsController(final ExpressionContext expression) {
        ParseTree current = expression;
        while (current != null) {
            final var invocation = Invocation.of(current);
            if (invocation.isPresent()) {
                return DISPOSABLE_TYPES.contains(invocation.get().className());
            }
            // The first child holds the value; what may follow is a cascade such as ..addListener()
            current = current.getChildCount() == 0 ? null : current.getChild(0);
        }
        return false;
    }

    private boolean isDisposed(final ClassDefinitionContext stateClass, final String field) {
        for (final ClassMemberDefinitionContext member : stateClass.classMemberDefinition()) {
            if (isDisposeMethod(member) && texts(member.functionBody()).contains(field)) {
                return true;
            }
        }
        return callsDispose(texts(stateClass), field);
    }

    private static boolean isDisposeMethod(final ClassMemberDefinitionContext member) {
        return member.functionBody() != null && member.methodSignature() != null
                && member.methodSignature().functionSignature() != null
                && member.methodSignature().functionSignature().identifier() != null
                && "dispose".equals(
                        member.methodSignature().functionSignature().identifier().getText());
    }

    /** Matches field.dispose(), field?.dispose() and field!.dispose() anywhere in the class. */
    private static boolean callsDispose(final List<String> tokens, final String field) {
        for (int i = 0; i < tokens.size(); i++) {
            if (!tokens.get(i).equals(field)) {
                continue;
            }
            int next = i + 1;
            while (next < tokens.size() && MEMBER_ACCESS.contains(tokens.get(next))) {
                next++;
            }
            if (next > i + 1 && next < tokens.size() && tokens.get(next).equals("dispose")) {
                return true;
            }
        }
        return false;
    }

    private List<String> texts(final ParserRuleContext node) {
        final List<String> texts = new ArrayList<>();
        for (int i = node.getStart().getTokenIndex(); i <= node.getStop().getTokenIndex(); i++) {
            final Token token = stream.get(i);
            if (token.getChannel() == Token.DEFAULT_CHANNEL) {
                texts.add(token.getText());
            }
        }
        return texts;
    }
}
