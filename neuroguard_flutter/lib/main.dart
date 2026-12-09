import 'package:flutter/material.dart';
import 'package:firebase_core/firebase_core.dart';

import 'screens/patient_home_screen.dart';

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

  runApp(const NeuroGuardFlutterApp());
}

class NeuroGuardFlutterApp extends StatelessWidget {
  const NeuroGuardFlutterApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      title: 'NeuroGuard Patient Home',
      theme: ThemeData(
        colorScheme: ColorScheme.fromSeed(seedColor: const Color(0xFF2E7D32)),
        useMaterial3: true,
      ),
      home: const PatientHomeScreen(),
    );
  }
}