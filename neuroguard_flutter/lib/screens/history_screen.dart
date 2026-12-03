import 'dart:math';

import 'package:flutter/material.dart';
import 'package:firebase_database/firebase_database.dart';

class VitalReading {
  final int heartRate;
  final double gsr;
  final String status;
  final String timestamp;

  VitalReading({
    required this.heartRate,
    required this.gsr,
    required this.status,
    required this.timestamp,
  });

  bool get isStressed => status == "High Stress";

  factory VitalReading.fromMap(Map<dynamic, dynamic> map) {
    return VitalReading(
      heartRate: (map['bpm'] ?? 75) as int,
      gsr: ((map['gsr'] ?? 300) as num).toDouble(),
      status: (map['status'] ?? "Normal").toString(),
      timestamp: (map['timestamp'] ?? "Just now").toString(),
    );
  }
}

class HistoryScreen extends StatelessWidget {
  const HistoryScreen({super.key});

  DatabaseReference get _readingsRef =>
      FirebaseDatabase.instance.ref('readings');

  Future<void> _pushSimulatedReadingToCloud() async {
    final random = Random();
    final isStressed = random.nextBool();
    final bpm = isStressed ? 115 + random.nextInt(25) : 68 + random.nextInt(20);
    final gsr = isStressed
        ? 750 + random.nextInt(200)
        : 250 + random.nextInt(150);
    final now = TimeOfDay.now();
    final timeStr =
        "${now.hourOfPeriod == 0 ? 12 : now.hourOfPeriod}:${now.minute.toString().padLeft(2, '0')} ${now.period == DayPeriod.am ? 'AM' : 'PM'}";

    await _readingsRef.push().set({
      'bpm': bpm,
      'gsr': gsr,
      'status': isStressed ? "High Stress" : "Normal",
      'timestamp': timeStr,
    });
  }

  List<VitalReading> get _fallbackReadings => [
    VitalReading(
      heartRate: 124,
      gsr: 840,
      status: "High Stress",
      timestamp: "12:45 PM",
    ),
    VitalReading(
      heartRate: 76,
      gsr: 310,
      status: "Normal",
      timestamp: "12:30 PM",
    ),
  ];

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFFF6F8FB),
      appBar: AppBar(
        title: const Text("Cloud Vital Signs History"),
        backgroundColor: const Color(0xFF1976D2),
        foregroundColor: Colors.white,
        actions: [
          IconButton(
            tooltip: "Simulate Cloud Reading",
            icon: const Icon(Icons.cloud_upload),
            onPressed: _pushSimulatedReadingToCloud,
          ),
        ],
      ),
      body: StreamBuilder<DatabaseEvent>(
        stream: _readingsRef.onValue,
        builder: (context, snapshot) {
          List<VitalReading> items = _fallbackReadings;

          if (snapshot.hasData && snapshot.data!.snapshot.value != null) {
            final rawData =
                snapshot.data!.snapshot.value as Map<dynamic, dynamic>;
            items = rawData.values
                .map((e) => VitalReading.fromMap(e as Map<dynamic, dynamic>))
                .toList()
                .reversed
                .toList();
          }

          return ListView.builder(
            padding: const EdgeInsets.all(16),
            itemCount: items.length,
            itemBuilder: (context, index) {
              final item = items[index];
              final statusColor = item.isStressed
                  ? const Color(0xFFE53935)
                  : const Color(0xFF43A047);

              return Card(
                margin: const EdgeInsets.only(bottom: 12),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                  side: BorderSide(
                    color: statusColor.withOpacity(0.4),
                    width: 1.2,
                  ),
                ),
                child: ListTile(
                  contentPadding: const EdgeInsets.symmetric(
                    horizontal: 16,
                    vertical: 8,
                  ),
                  leading: CircleAvatar(
                    backgroundColor: statusColor.withOpacity(0.15),
                    child: Icon(
                      item.isStressed ? Icons.warning_rounded : Icons.favorite,
                      color: statusColor,
                    ),
                  ),
                  title: Text(
                    "${item.heartRate} BPM  |  GSR: ${item.gsr.toInt()}",
                    style: const TextStyle(
                      fontWeight: FontWeight.bold,
                      fontSize: 16,
                    ),
                  ),
                  subtitle: Padding(
                    padding: const EdgeInsets.only(top: 4),
                    child: Text("Synced at ${item.timestamp}"),
                  ),
                  trailing: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 10,
                      vertical: 6,
                    ),
                    decoration: BoxDecoration(
                      color: statusColor,
                      borderRadius: BorderRadius.circular(8),
                    ),
                    child: Text(
                      item.status,
                      style: const TextStyle(
                        color: Colors.white,
                        fontWeight: FontWeight.bold,
                        fontSize: 12,
                      ),
                    ),
                  ),
                ),
              );
            },
          );
        },
      ),
    );
  }
}
