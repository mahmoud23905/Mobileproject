import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:neuroguard_flutter/screens/patient_home_screen.dart';

void main() {
  testWidgets('Patient home renders BPM and GSR labels', (WidgetTester tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: PatientHomeScreen(enableFirebase: false),
      ),
    );

    expect(find.text('Patient Live Vitals'), findsOneWidget);
    expect(find.text('Heart Rate'), findsOneWidget);
    expect(find.text('GSR Level'), findsOneWidget);
  });
}