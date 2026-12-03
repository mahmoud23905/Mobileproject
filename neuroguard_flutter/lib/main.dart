import 'package:flutter/material.dart';
import 'package:firebase_core/firebase_core.dart';

import 'screens/breathing_screen.dart';
import 'screens/history_screen.dart';

void main() async {
  WidgetsFlutterBinding.ensureInitialized();

  await Firebase.initializeApp(
    options: const FirebaseOptions(
      apiKey: "AIzaSyCsUfVM1KKtfmu75TRG4C-jPgwpscNe3BE",
      appId: "1:977190794900:web:155f1bbf098e8b4067a681",
      messagingSenderId: "977190794900",
      projectId: "neuroguard-2bc15",
      authDomain: "neuroguard-2bc15.firebaseapp.com",
      storageBucket: "neuroguard-2bc15.firebasestorage.app",

      databaseURL: "https://neuroguard-2bc15-default-rtdb.firebaseio.com/",
    ),
  );

  runApp(
    const MaterialApp(
      debugShowCheckedModeBanner: false,
      home: TestLauncherScreen(),
    ),
  );
}

class TestLauncherScreen extends StatelessWidget {
  const TestLauncherScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text("NeuroGuard - Cloud & UI Test")),
      body: Center(
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            ElevatedButton(
              onPressed: () => Navigator.push(
                context,
                MaterialPageRoute(builder: (_) => const BreathingScreen()),
              ),
              child: const Text("Open Breathing Screen"),
            ),
            const SizedBox(height: 20),
            ElevatedButton(
              onPressed: () => Navigator.push(
                context,
                MaterialPageRoute(builder: (_) => const HistoryScreen()),
              ),
              child: const Text("Open Cloud History Screen"),
            ),
          ],
        ),
      ),
    );
  }
}
