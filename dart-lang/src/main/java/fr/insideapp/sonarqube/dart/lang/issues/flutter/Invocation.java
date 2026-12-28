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

import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ArgumentListContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ArgumentsContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ConstObjectExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.ConstructorInvocationContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.NamedArgumentContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.NayaExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.PostfixExpressionContext;
import fr.insideapp.sonarqube.dart.lang.antlr.generated.Dart2Parser.SelectorContext;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.tree.ParseTree;

import java.util.Optional;

/**
 * A call or constructor invocation: {@code ListView.builder(...)}, {@code new Foo(...)},
 * {@code setState(...)}. For a chain such as {@code a.b(1).c(2)} it is the first call.
 */
record Invocation(String name, ArgumentsContext arguments, int line) {

    static Optional<Invocation> of(final ParseTree tree) {
        if (tree instanceof PostfixExpressionContext postfix) {
            return ofPostfix(postfix);
        }
        if (tree instanceof ConstObjectExpressionContext constant && constant.dtype() != null) {
            return create(constant.dtype().getText(), constant.arguments(), constant);
        }
        if (tree instanceof NayaExpressionContext creation && creation.dtype() != null) {
            return create(creation.dtype().getText(), creation.arguments(), creation);
        }
        if (tree instanceof ConstructorInvocationContext generic && generic.typeName() != null) {
            return create(generic.typeName().getText(), generic.arguments(), generic);
        }
        return Optional.empty();
    }

    private static Optional<Invocation> ofPostfix(final PostfixExpressionContext postfix) {
        if (postfix.primary() == null) {
            return Optional.empty();
        }
        final StringBuilder name = new StringBuilder(postfix.primary().getText());
        for (final SelectorContext selector : postfix.selector()) {
            if (selector.argumentPart() != null) {
                return create(name.toString(), selector.argumentPart().arguments(), postfix);
            }
            name.append(selector.getText());
        }
        return Optional.empty();
    }

    private static Optional<Invocation> create(final String name, final ArgumentsContext arguments,
                                               final ParserRuleContext node) {
        return arguments == null
                ? Optional.empty()
                : Optional.of(new Invocation(name, arguments, node.getStart().getLine()));
    }

    /** The invoked class without type arguments or named constructor: "ListView" for ListView.builder. */
    String className() {
        return name.split("[.<]", 2)[0];
    }

    Optional<NamedArgumentContext> argument(final String label) {
        final ArgumentListContext list = arguments.argumentList();
        if (list == null) {
            return Optional.empty();
        }
        return list.namedArgument().stream()
                .filter(argument -> argument.label() != null && argument.expression() != null)
                .filter(argument -> argument.label().getText().equals(label + ":"))
                .findFirst();
    }

    boolean hasArgument(final String label, final String value) {
        return argument(label)
                .filter(argument -> argument.expression().getText().equals(value))
                .isPresent();
    }
}
