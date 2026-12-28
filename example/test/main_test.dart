import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:sonar_flutter_plus_example/main.dart';

void main() {
  testWidgets('shows the greeting for the entered name', (tester) async {
    await tester.pumpWidget(const MaterialApp(home: GreetingPage()));

    await tester.enterText(find.byType(TextField), 'Sam');
    await tester.tap(find.text('Greet'));
    await tester.pump();

    expect(find.text('Hello Sam'), findsOneWidget);
  });
}
