import 'dart:math';

import 'package:firebase_database/firebase_database.dart';
import 'package:flutter/material.dart';
import 'package:fluttertoast/fluttertoast.dart';

class VitalReading {
  final String? id;
  final int heartRate;
  final double gsr;
  final String status;
  final String timestamp;

  VitalReading({
    this.id,
    required this.heartRate,
    required this.gsr,
    required this.status,
    required this.timestamp,
  });

  bool get isStressed =>
      status.toLowerCase().contains('stress') ||
      status.toLowerCase().contains('high') ||
      heartRate >= 105;

  factory VitalReading.fromMap(Map<dynamic, dynamic> map, {String? id}) {
    return VitalReading(
      id: id,
      heartRate: ((map['bpm'] ?? 75) as num).toInt(),
      gsr: ((map['gsr'] ?? 300) as num).toDouble(),
      status: (map['status'] ?? "Normal").toString(),
      timestamp: (map['timestamp'] ?? "Just now").toString(),
    );
  }
}

class HistoryScreen extends StatefulWidget {
  const HistoryScreen({super.key});

  @override
  State<HistoryScreen> createState() => _HistoryScreenState();
}

class _HistoryScreenState extends State<HistoryScreen> {
  DatabaseReference get _readingsRef =>
      FirebaseDatabase.instance.ref('readings');

  final List<String> _filters = ['All', 'High Stress', 'Normal'];
  String _selectedFilter = 'All';
  bool _toggleStressNext = true;

  final List<VitalReading> _localFallbackReadings = [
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

  Future<void> _pushSimulatedReadingToCloud() async {
    final random = Random();
    final isStressed = _toggleStressNext;
    _toggleStressNext = !_toggleStressNext;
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

    Fluttertoast.showToast(
      msg: "Added new reading ($bpm BPM)",
      toastLength: Toast.LENGTH_SHORT,
      gravity: ToastGravity.BOTTOM,
    );
  }

  void _showReadingToast(VitalReading item) {
    Fluttertoast.showToast(
      msg:
          "${item.status}: ${item.heartRate} BPM, GSR ${item.gsr.toInt()} (${item.timestamp})",
      toastLength: Toast.LENGTH_SHORT,
      gravity: ToastGravity.CENTER,
    );
  }

  Future<void> _deleteReading(
    VitalReading item,
    int index,
    bool isCloud,
  ) async {
    if (isCloud && item.id != null) {
      await _readingsRef.child(item.id!).remove();
    } else {
      setState(() {
        _localFallbackReadings.remove(item);
      });
    }

    Fluttertoast.showToast(
      msg: "Reading deleted",
      toastLength: Toast.LENGTH_SHORT,
      gravity: ToastGravity.BOTTOM,
    );
  }

  @override
  Widget build(BuildContext context) {
    return StreamBuilder<DatabaseEvent>(
      stream: _readingsRef.onValue,
      builder: (context, snapshot) {
        bool isCloudData = false;
        List<VitalReading> allItems = List.from(_localFallbackReadings);

        if (snapshot.hasData && snapshot.data!.snapshot.value != null) {
          isCloudData = true;
          final rawData =
              snapshot.data!.snapshot.value as Map<dynamic, dynamic>;
          final sortedEntries = rawData.entries.toList()
            ..sort((a, b) => b.key.toString().compareTo(a.key.toString()));
          allItems = sortedEntries
              .where((entry) => entry.value is Map)
              .map(
                (entry) => VitalReading.fromMap(
                  entry.value as Map<dynamic, dynamic>,
                  id: entry.key.toString(),
                ),
              )
              .toList();
        }

        final filteredItems = _selectedFilter == 'All'
            ? allItems
            : (_selectedFilter == 'High Stress'
                ? allItems.where((r) => r.isStressed).toList()
                : allItems.where((r) => !r.isStressed).toList());

        return Scaffold(
          backgroundColor: const Color(0xFFF6F8FB),
          appBar: AppBar(
            title: Text("History (${filteredItems.length} readings)"),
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
          body: Column(
            children: [
              Padding(
                padding: const EdgeInsets.fromLTRB(16, 12, 16, 4),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    const Text(
                      "Filter by Status:",
                      style: TextStyle(
                        fontWeight: FontWeight.bold,
                        fontSize: 15,
                      ),
                    ),
                    DropdownButton<String>(
                      value: _selectedFilter,
                      items: _filters
                          .map(
                            (status) => DropdownMenuItem<String>(
                              value: status,
                              child: Text(status),
                            ),
                          )
                          .toList(),
                      onChanged: (value) {
                        if (value != null) {
                          setState(() {
                            _selectedFilter = value;
                          });
                        }
                      },
                    ),
                  ],
                ),
              ),
              const Padding(
                padding: EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                child: Align(
                  alignment: Alignment.centerLeft,
                  child: Text(
                    "Tap item for Toast details - Long press to delete",
                    style: TextStyle(fontSize: 12, color: Colors.black54),
                  ),
                ),
              ),
              Expanded(
                child: ListView.builder(
                  padding: const EdgeInsets.all(16),
                  itemCount: filteredItems.length,
                  itemBuilder: (context, index) {
                    final item = filteredItems[index];
                    final statusColor = item.isStressed
                        ? const Color(0xFFE53935)
                        : const Color(0xFF43A047);

                    return Card(
                      margin: const EdgeInsets.only(bottom: 12),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                        side: BorderSide(
                          color: statusColor.withValues(alpha: 0.4),
                          width: 1.2,
                        ),
                      ),
                      child: ListTile(
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 16,
                          vertical: 8,
                        ),
                        onTap: () => _showReadingToast(item),
                        onLongPress: () =>
                            _deleteReading(item, index, isCloudData),
                        leading: CircleAvatar(
                          backgroundColor: statusColor.withValues(alpha: 0.15),
                          child: Icon(
                            item.isStressed
                                ? Icons.warning_rounded
                                : Icons.favorite,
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
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}