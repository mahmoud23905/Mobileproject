import 'dart:async';
import 'dart:math';

import 'package:firebase_database/firebase_database.dart';
import 'package:flutter/material.dart';
import 'package:fluttertoast/fluttertoast.dart';

import 'breathing_screen.dart';
import 'history_screen.dart';

class PatientHomeScreen extends StatefulWidget {
  final bool enableFirebase;

  const PatientHomeScreen({super.key, this.enableFirebase = true});

  @override
  State<PatientHomeScreen> createState() => _PatientHomeScreenState();
}

class _PatientHomeScreenState extends State<PatientHomeScreen> {
  DatabaseReference? _readingsRef;
  DatabaseReference? _deviceRef;
  StreamSubscription<DatabaseEvent>? _readingsSub;
  StreamSubscription<DatabaseEvent>? _deviceSub;
  final GlobalKey<FormState> _bpmFormKey = GlobalKey<FormState>();
  final TextEditingController _bpmController = TextEditingController();

  int _bpm = 74;
  double _gsr = 310;
  bool _isStressed = false;
  String _statusLabel = 'Normal';
  String _lastUpdated = 'Baseline';
  String _deviceId = 'ESP32-SISR-01';
  int _battery = 96;
  String _lockStatus = 'SECURED';
  late bool _liveCloudEnabled;

  @override
  void initState() {
    super.initState();
    _liveCloudEnabled = widget.enableFirebase;
    if (widget.enableFirebase) {
      _readingsRef = FirebaseDatabase.instance.ref('readings');
      _deviceRef = FirebaseDatabase.instance.ref('device_status');
      _subscribeToLatestReading();
      _subscribeToDeviceStatus();
    } else {
      _lastUpdated = 'Local / Test Mode';
    }
  }

  void _subscribeToDeviceStatus() {
    _deviceSub?.cancel();
    if (!widget.enableFirebase || !_liveCloudEnabled) return;
    _deviceRef ??= FirebaseDatabase.instance.ref('device_status');
    _deviceSub = _deviceRef!.onValue.listen((event) {
      if (!mounted || !_liveCloudEnabled) return;
      final raw = event.snapshot.value;
      if (raw is Map) {
        final lock = (raw['lockStatus'] ?? 'SECURED').toString();
        final bpmVal = raw['bpm'];
        final gsrVal = raw['gsr'];
        final statusStr = (raw['status'] ?? _statusLabel).toString();
        final batVal = raw['battery'];
        final devId = (raw['deviceId'] ?? 'ESP32-SISR-01').toString();
        final ts = (raw['timestamp'] ?? 'Live').toString();
        final src = (raw['source'] ?? 'Cloud').toString();

        final parsedBpm = bpmVal is num ? bpmVal.toInt() : _bpm;
        final parsedGsr = gsrVal is num ? gsrVal.toDouble() : _gsr;
        final stressed = statusStr.toLowerCase().contains('stress') ||
            statusStr.toLowerCase().contains('high') ||
            lock.toUpperCase().contains('TAMPER') ||
            parsedBpm >= 105 ||
            parsedGsr >= 650;

        setState(() {
          _deviceId = devId;
          _battery = batVal is num ? batVal.toInt() : _battery;
          _lockStatus = lock;
          _bpm = parsedBpm;
          _gsr = parsedGsr;
          _isStressed = stressed;
          _statusLabel = lock.toUpperCase().contains('TAMPER')
              ? 'TAMPER ALERT'
              : (stressed ? 'High Stress' : 'Normal');
          _lastUpdated = ts + ' (' + src + ')';
        });
      }
    }, onError: (_) {});
  }

  void _subscribeToLatestReading() {
    _readingsSub?.cancel();
    if (!widget.enableFirebase || !_liveCloudEnabled) return;

    _readingsRef ??= FirebaseDatabase.instance.ref('readings');
    _readingsSub = _readingsRef!.limitToLast(1).onValue.listen((event) {
      if (!mounted || !_liveCloudEnabled) return;
      final raw = event.snapshot.value;
      if (raw is Map) {
        final latestEntry = raw.values.last;
        if (latestEntry is Map) {
          final reading = VitalReading.fromMap(latestEntry);
          _applyReading(reading);
        }
      }
    }, onError: (_) {});
  }

  void _applyReading(VitalReading reading) {
    final stressed =
        reading.isStressed ||
        reading.status.toLowerCase().contains('stress') ||
        reading.status.toLowerCase().contains('high') ||
        reading.heartRate >= 105 ||
        reading.gsr >= 650;

    setState(() {
      _bpm = reading.heartRate;
      _gsr = reading.gsr;
      _isStressed = stressed;
      _statusLabel = stressed ? 'High Stress' : 'Normal';
      _lastUpdated = reading.timestamp;
    });
  }

  void _pushCloudUpdate(int bpm, double gsr, bool stressed, String timeStr, String tag) {
    if (!widget.enableFirebase) return;
    final statusStr = stressed ? 'High Stress' : 'Normal';
    FirebaseDatabase.instance.ref('readings').push().set({
      'bpm': bpm,
      'gsr': gsr.toInt(),
      'status': statusStr,
      'timestamp': timeStr + ' (' + tag + ')',
      'source': 'Flutter App',
      'battery': _battery,
      'lockStatus': 'SECURED',
    }).then((_) {
      Fluttertoast.showToast(msg: 'Synced to Cloud: ' + bpm.toString() + ' BPM (' + statusStr + ')');
    }).catchError((e) {
      Fluttertoast.showToast(msg: 'Firebase Save Failed: ' + e.toString());
    });
    FirebaseDatabase.instance.ref('device_status').set({
      'deviceId': _deviceId,
      'bpm': bpm,
      'gsr': gsr.toInt(),
      'status': statusStr,
      'battery': _battery,
      'lockStatus': 'SECURED',
      'source': 'Flutter App',
      'timestamp': timeStr,
    }).catchError((_) {});
  }

  void _sendRemoteCalmCommand() {
    if (!widget.enableFirebase) {
      Fluttertoast.showToast(msg: 'Firebase disabled in test mode');
      return;
    }
    FirebaseDatabase.instance.ref('remote_command').set({
      'action': 'START_BREATHING',
      'timestamp': DateTime.now().millisecondsSinceEpoch,
      'source': 'Flutter Remote Dashboard',
    }).then((_) {
      Fluttertoast.showToast(msg: 'Remote Calm Sent -> Launching Breathing on Android');
    }).catchError((e) {
      Fluttertoast.showToast(msg: 'Remote Command Failed: ' + e.toString());
    });
  }

  void _applyManualBpm() {
    if (!(_bpmFormKey.currentState?.validate() ?? false)) return;
    final int enteredBpm = int.parse(_bpmController.text.trim());

    final bool stressed = enteredBpm >= 105;
    final double gsrVal = stressed ? 795.0 : 295.0;
    final now = TimeOfDay.now();
    final timeStr =
        (now.hourOfPeriod == 0 ? 12 : now.hourOfPeriod).toString() +
        ':' +
        now.minute.toString().padLeft(2, '0') +
        ' ' +
        (now.period == DayPeriod.am ? 'AM' : 'PM');

    setState(() {
      _bpm = enteredBpm;
      _gsr = gsrVal;
      _isStressed = stressed;
      _lockStatus = 'SECURED';
      _statusLabel = stressed ? 'High Stress' : 'Normal';
      _lastUpdated = timeStr + ' (Manual)';
    });
    _pushCloudUpdate(enteredBpm, gsrVal, stressed, timeStr, 'Manual');
    _bpmController.clear();
    FocusScope.of(context).unfocus();
  }

  void _setSimulatedState({required bool stressed}) {
    final random = Random();
    final bpm = stressed ? 118 + random.nextInt(18) : 68 + random.nextInt(16);
    final gsr = stressed
        ? (760 + random.nextInt(180)).toDouble()
        : (240 + random.nextInt(140)).toDouble();
    final now = TimeOfDay.now();
    final timeStr =
        (now.hourOfPeriod == 0 ? 12 : now.hourOfPeriod).toString() +
        ':' +
        now.minute.toString().padLeft(2, '0') +
        ' ' +
        (now.period == DayPeriod.am ? 'AM' : 'PM');

    setState(() {
      _bpm = bpm;
      _gsr = gsr;
      _isStressed = stressed;
      _lockStatus = 'SECURED';
      _statusLabel = stressed ? 'High Stress' : 'Normal';
      _lastUpdated = timeStr + ' (Simulated)';
    });
    _pushCloudUpdate(bpm, gsr, stressed, timeStr, 'Flutter Sim');
  }

  void _enableLiveSync() {
    if (!widget.enableFirebase) {
      setState(() {
        _lastUpdated = 'Firebase disabled in this mode';
      });
      return;
    }

    setState(() {
      _liveCloudEnabled = true;
      _lastUpdated = 'Syncing...';
    });
    _subscribeToLatestReading();
    _subscribeToDeviceStatus();
  }

  @override
  void dispose() {
    _readingsSub?.cancel();
    _deviceSub?.cancel();
    _bpmController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final Color cardColor = _isStressed
        ? const Color(0xFFD32F2F)
        : const Color(0xFF2E7D32);
    final Color softBadgeColor = Colors.white.withValues(alpha: 0.2);

    return Scaffold(
      backgroundColor: const Color(0xFFF5F7FA),
      appBar: AppBar(
        title: const Text('NeuroGuard - Patient Home'),
        backgroundColor: cardColor,
        foregroundColor: Colors.white,
        actions: [
          IconButton(
            tooltip: _liveCloudEnabled
                ? 'Live Cloud Active'
                : 'Enable Live Cloud',
            icon: Icon(_liveCloudEnabled ? Icons.cloud_done : Icons.cloud_off),
            onPressed: _enableLiveSync,
          ),
        ],
      ),
      body: SingleChildScrollView(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            AnimatedContainer(
              duration: const Duration(milliseconds: 300),
              curve: Curves.easeInOut,
              padding: const EdgeInsets.all(20),
              decoration: BoxDecoration(
                color: cardColor,
                borderRadius: BorderRadius.circular(20),
                boxShadow: [
                  BoxShadow(
                    color: cardColor.withValues(alpha: 0.35),
                    blurRadius: 14,
                    offset: const Offset(0, 6),
                  ),
                ],
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text(
                        'Patient Live Vitals',
                        style: TextStyle(
                          color: Colors.white,
                          fontSize: 18,
                          fontWeight: FontWeight.bold,
                        ),
                      ),
                      Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 6,
                        ),
                        decoration: BoxDecoration(
                          color: softBadgeColor,
                          borderRadius: BorderRadius.circular(20),
                        ),
                        child: Row(
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            Icon(
                              _isStressed
                                  ? Icons.warning_amber_rounded
                                  : Icons.check_circle_outline,
                              color: Colors.white,
                              size: 16,
                            ),
                            const SizedBox(width: 6),
                            Text(
                              _statusLabel,
                              style: const TextStyle(
                                color: Colors.white,
                                fontWeight: FontWeight.bold,
                                fontSize: 13,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 10),
                  Container(
                    padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    decoration: BoxDecoration(
                      color: Colors.black.withValues(alpha: 0.18),
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: Row(
                      children: [
                        const Icon(Icons.watch, color: Colors.white, size: 15),
                        const SizedBox(width: 6),
                        Expanded(
                          child: Text(
                            _deviceId + '  |  Bat: ' + _battery.toString() + '%  |  Lock: ' + _lockStatus,
                            style: const TextStyle(
                              color: Colors.white,
                              fontSize: 12,
                              fontWeight: FontWeight.w500,
                            ),
                            overflow: TextOverflow.ellipsis,
                          ),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(height: 16),
                  Row(
                    children: [
                      Expanded(
                        child: _VitalMetricTile(
                          icon: Icons.favorite,
                          label: 'Heart Rate',
                          value: _bpm.toString(),
                          unit: 'BPM',
                        ),
                      ),
                      const SizedBox(width: 12),
                      Expanded(
                        child: _VitalMetricTile(
                          icon: Icons.sensors,
                          label: 'GSR Level',
                          value: _gsr.toStringAsFixed(0),
                          unit: 'uS',
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 16),
                  Text(
                    _isStressed
                        ? 'Elevated stress indicators detected. Consider a guided breathing session.'
                        : 'Vitals are within a calm baseline range.',
                    style: const TextStyle(color: Colors.white, fontSize: 14),
                  ),
                  const SizedBox(height: 8),
                  Text(
                    'Updated: ' + _lastUpdated,
                    style: TextStyle(
                      color: Colors.white.withValues(alpha: 0.85),
                      fontSize: 12,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 16),

            ElevatedButton.icon(
              onPressed: _sendRemoteCalmCommand,
              icon: const Icon(Icons.send_to_mobile),
              label: const Text('Send Remote Emergency Calm to Android'),
              style: ElevatedButton.styleFrom(
                backgroundColor: const Color(0xFF0F766E),
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(vertical: 15),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
              ),
            ),
            const SizedBox(height: 20),

            const Text(
              'Manual BPM Test (Lab 08)',
              style: TextStyle(
                fontSize: 16,
                fontWeight: FontWeight.bold,
                color: Color(0xFF1E293B),
              ),
            ),
            const SizedBox(height: 10),
            Form(
              key: _bpmFormKey,
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Expanded(
                    child: TextFormField(
                      controller: _bpmController,
                      validator: (v) {
                        final n = int.tryParse((v ?? '').trim());
                        if (n == null || n < 30 || n > 240) {
                          return 'Enter valid BPM (30 - 240)';
                        }
                        return null;
                      },
                      keyboardType: TextInputType.number,
                      decoration: InputDecoration(
                        labelText: 'Enter Heart Rate (BPM)',
                        prefixIcon: const Icon(Icons.monitor_heart_outlined),
                        border: OutlineInputBorder(
                          borderRadius: BorderRadius.circular(12),
                        ),
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 12,
                          vertical: 14,
                        ),
                      ),
                    ),
                  ),
                  const SizedBox(width: 10),
                  ElevatedButton(
                    onPressed: _applyManualBpm,
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFF1976D2),
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(
                        horizontal: 20,
                        vertical: 16,
                      ),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                    child: const Text('Apply'),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 20),

            const Text(
              'Stress State Controls',
              style: TextStyle(
                fontSize: 16,
                fontWeight: FontWeight.bold,
                color: Color(0xFF1E293B),
              ),
            ),
            const SizedBox(height: 10),
            Row(
              children: [
                Expanded(
                  child: ElevatedButton.icon(
                    onPressed: () => _setSimulatedState(stressed: false),
                    icon: const Icon(Icons.spa),
                    label: const Text('Calm (Green)'),
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFF2E7D32),
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(vertical: 14),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: ElevatedButton.icon(
                    onPressed: () => _setSimulatedState(stressed: true),
                    icon: const Icon(Icons.bolt),
                    label: const Text('Stress (Red)'),
                    style: ElevatedButton.styleFrom(
                      backgroundColor: const Color(0xFFD32F2F),
                      foregroundColor: Colors.white,
                      padding: const EdgeInsets.symmetric(vertical: 14),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(12),
                      ),
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 24),

            const Text(
              'Patient Tools',
              style: TextStyle(
                fontSize: 16,
                fontWeight: FontWeight.bold,
                color: Color(0xFF1E293B),
              ),
            ),
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: () => Navigator.push(
                context,
                MaterialPageRoute(builder: (_) => const BreathingScreen()),
              ),
              icon: const Icon(Icons.air),
              label: const Text('Guided Breathing Exercise'),
              style: OutlinedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 14),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
            ),
            const SizedBox(height: 10),
            OutlinedButton.icon(
              onPressed: () => Navigator.push(
                context,
                MaterialPageRoute(builder: (_) => const HistoryScreen()),
              ),
              icon: const Icon(Icons.history),
              label: const Text('Cloud Vital Signs History'),
              style: OutlinedButton.styleFrom(
                padding: const EdgeInsets.symmetric(vertical: 14),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(12),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _VitalMetricTile extends StatelessWidget {
  final IconData icon;
  final String label;
  final String value;
  final String unit;

  const _VitalMetricTile({
    required this.icon,
    required this.label,
    required this.value,
    required this.unit,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.16),
        borderRadius: BorderRadius.circular(14),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Icon(icon, color: Colors.white, size: 18),
              const SizedBox(width: 6),
              Text(
                label,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 13,
                  fontWeight: FontWeight.w500,
                ),
              ),
            ],
          ),
          const SizedBox(height: 10),
          Row(
            crossAxisAlignment: CrossAxisAlignment.baseline,
            textBaseline: TextBaseline.alphabetic,
            children: [
              Text(
                value,
                style: const TextStyle(
                  color: Colors.white,
                  fontSize: 28,
                  fontWeight: FontWeight.bold,
                ),
              ),
              const SizedBox(width: 4),
              Text(
                unit,
                style: TextStyle(
                  color: Colors.white.withValues(alpha: 0.9),
                  fontSize: 13,
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}