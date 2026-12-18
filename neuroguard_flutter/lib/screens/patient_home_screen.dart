import 'dart:async';
import 'dart:math';

import 'package:firebase_database/firebase_database.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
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
  final TextEditingController _pinController = TextEditingController();

  int _bpm = 74;
  double _gsr = 310;
  bool _isStressed = false;
  String _statusLabel = 'Normal';
  String _lastUpdated = 'Baseline';
  String _deviceId = 'ESP32-SISR-01';
  int _battery = 96;
  String _lockStatus = 'SECURED';
  int _riskScore = 18;
  String _riskLevel = 'LOW';
  String _riskTrend = 'Stable';
  double _lat = 30.0444;
  double _lng = 31.2357;
  String _safeZone = 'INSIDE SAFE ZONE';
  final List<int> _bpmHistory = <int>[72, 74, 73, 76, 74];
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

  void _appendBpmPoint(int bpm) {
    _bpmHistory.add(bpm.clamp(45, 175));
    if (_bpmHistory.length > 15) {
      _bpmHistory.removeAt(0);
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
        final rScore = raw['riskScore'];
        final rLevel = (raw['riskLevel'] ?? _riskLevel).toString();
        final rTrend = (raw['riskTrend'] ?? _riskTrend).toString();
        final latVal = raw['lat'];
        final lngVal = raw['lng'];
        final zoneStr = (raw['safeZone'] ?? _safeZone).toString();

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
          _riskScore = rScore is num
              ? rScore.toInt().clamp(0, 100)
              : (stressed ? 84 : 22);
          _riskLevel = rLevel;
          _riskTrend = rTrend;
          _lat = latVal is num ? latVal.toDouble() : _lat;
          _lng = lngVal is num ? lngVal.toDouble() : _lng;
          _safeZone = zoneStr;
          _appendBpmPoint(parsedBpm);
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
      if (!_lockStatus.toUpperCase().contains('TAMPER')) {
        _statusLabel = stressed ? 'High Stress' : 'Normal';
      }
      _lastUpdated = reading.timestamp;
      _appendBpmPoint(reading.heartRate);
    });
  }

  void _pushCloudUpdate(int bpm, double gsr, bool stressed, String timeStr, String tag) {
    if (!widget.enableFirebase) return;
    final statusStr = stressed ? 'High Stress' : 'Normal';
    final computedRisk = stressed ? 82 : 20;
    final computedLevel = stressed ? 'CRITICAL' : 'LOW';
    FirebaseDatabase.instance.ref('readings').push().set({
      'bpm': bpm,
      'gsr': gsr.toInt(),
      'status': statusStr,
      'timestamp': timeStr + ' (' + tag + ')',
      'source': 'Flutter App',
      'battery': _battery,
      'lockStatus': 'SECURED',
      'riskScore': computedRisk,
      'riskLevel': computedLevel,
      'riskTrend': stressed ? 'Rising Fast' : 'Stable',
      'lat': _lat,
      'lng': _lng,
      'safeZone': _safeZone,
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
      'riskScore': computedRisk,
      'riskLevel': computedLevel,
      'riskTrend': stressed ? 'Rising Fast' : 'Stable',
      'lat': _lat,
      'lng': _lng,
      'safeZone': _safeZone,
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

  void _unlockTamperRemotely() {
    if (_pinController.text.trim() != '1234') {
      Fluttertoast.showToast(msg: 'Invalid Caregiver PIN (Use 1234)');
      return;
    }
    _pinController.clear();
    if (!widget.enableFirebase) return;
    FirebaseDatabase.instance.ref('remote_command').set({
      'action': 'UNLOCK_TAMPER',
      'timestamp': DateTime.now().millisecondsSinceEpoch,
      'source': 'Flutter Caregiver PIN',
    }).then((_) {
      setState(() {
        _lockStatus = 'SECURED';
        _isStressed = false;
        _statusLabel = 'Normal';
        _riskScore = 18;
        _riskLevel = 'LOW';
      });
      Fluttertoast.showToast(msg: 'Tamper Lock Cleared Remotely on Android');
    }).catchError((_) {});
  }

  void _copyMapsLink() {
    final link = 'https://maps.google.com/?q=' +
        _lat.toStringAsFixed(5) +
        ',' +
        _lng.toStringAsFixed(5);
    Clipboard.setData(ClipboardData(text: link));
    Fluttertoast.showToast(msg: 'Copied Google Maps GPS Link: ' + link);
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
      _riskScore = stressed ? 82 : 20;
      _riskLevel = stressed ? 'CRITICAL' : 'LOW';
      _lastUpdated = timeStr + ' (Manual)';
      _appendBpmPoint(enteredBpm);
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
      _riskScore = stressed ? 85 : 19;
      _riskLevel = stressed ? 'CRITICAL' : 'LOW';
      _lastUpdated = timeStr + ' (Simulated)';
      _appendBpmPoint(bpm);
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
    _pinController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final Color cardColor = _isStressed
        ? const Color(0xFFD32F2F)
        : const Color(0xFF2E7D32);
    final Color softBadgeColor = Colors.white.withValues(alpha: 0.2);
    final bool isTamperLocked = _lockStatus.toUpperCase().contains('TAMPER');
    final Color riskColor = _riskScore >= 80
        ? const Color(0xFFDC2626)
        : (_riskScore >= 58 ? const Color(0xFFD97706) : const Color(0xFF16A34A));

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
                  const SizedBox(height: 14),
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
            const SizedBox(height: 14),

            if (isTamperLocked)
              Container(
                margin: const EdgeInsets.only(bottom: 14),
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: const Color(0xFFFEF2F2),
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(color: const Color(0xFFDC2626), width: 1.5),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text(
                      'SECURITY LOCK: TAMPER DETECTED',
                      style: TextStyle(
                        color: Color(0xFFB91C1C),
                        fontWeight: FontWeight.bold,
                        fontSize: 14,
                      ),
                    ),
                    const SizedBox(height: 8),
                    Row(
                      children: [
                        Expanded(
                          child: TextField(
                            controller: _pinController,
                            obscureText: true,
                            keyboardType: TextInputType.number,
                            decoration: const InputDecoration(
                              hintText: 'Caregiver PIN (1234)',
                              isDense: true,
                              border: OutlineInputBorder(),
                            ),
                          ),
                        ),
                        const SizedBox(width: 8),
                        ElevatedButton(
                          onPressed: _unlockTamperRemotely,
                          style: ElevatedButton.styleFrom(
                            backgroundColor: const Color(0xFFB91C1C),
                            foregroundColor: Colors.white,
                          ),
                          child: const Text('Unlock'),
                        ),
                      ],
                    ),
                  ],
                ),
              ),

            Container(
              padding: const EdgeInsets.all(16),
              decoration: BoxDecoration(
                color: const Color(0xFF0F172A),
                borderRadius: BorderRadius.circular(16),
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      const Text(
                        'Predictive Risk & Live BPM Trend',
                        style: TextStyle(
                          color: Colors.white,
                          fontWeight: FontWeight.bold,
                          fontSize: 14,
                        ),
                      ),
                      Container(
                        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
                        decoration: BoxDecoration(
                          color: riskColor,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: Text(
                          _riskScore.toString() + '% ' + _riskLevel,
                          style: const TextStyle(
                            color: Colors.white,
                            fontWeight: FontWeight.bold,
                            fontSize: 12,
                          ),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  ClipRRect(
                    borderRadius: BorderRadius.circular(6),
                    child: LinearProgressIndicator(
                      value: _riskScore / 100.0,
                      minHeight: 8,
                      backgroundColor: const Color(0xFF1E293B),
                      valueColor: AlwaysStoppedAnimation<Color>(riskColor),
                    ),
                  ),
                  const SizedBox(height: 6),
                  Text(
                    'Trend: ' + _riskTrend + '  |  Threshold: 105 BPM',
                    style: const TextStyle(color: Color(0xFF94A3B8), fontSize: 11),
                  ),
                  const SizedBox(height: 12),
                  SizedBox(
                    height: 110,
                    width: double.infinity,
                    child: CustomPaint(
                      painter: _LiveVitalChartPainter(
                        points: List<int>.from(_bpmHistory),
                        lineColor: _isStressed ? const Color(0xFFEF4444) : const Color(0xFF22C55E),
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),

            Container(
              padding: const EdgeInsets.all(14),
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(14),
                border: Border.all(color: const Color(0xFFE2E8F0)),
              ),
              child: Row(
                children: [
                  const Icon(Icons.location_on, color: Color(0xFF0284C7), size: 28),
                  const SizedBox(width: 10),
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          _safeZone,
                          style: const TextStyle(
                            fontWeight: FontWeight.bold,
                            fontSize: 13,
                            color: Color(0xFF0F172A),
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          'GPS: ' + _lat.toStringAsFixed(4) + ', ' + _lng.toStringAsFixed(4),
                          style: const TextStyle(fontSize: 12, color: Color(0xFF64748B)),
                        ),
                      ],
                    ),
                  ),
                  TextButton(
                    onPressed: _copyMapsLink,
                    child: const Text('Copy Maps'),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),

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

class _LiveVitalChartPainter extends CustomPainter {
  final List<int> points;
  final Color lineColor;

  _LiveVitalChartPainter({required this.points, required this.lineColor});

  @override
  void paint(Canvas canvas, Size size) {
    final gridPaint = Paint()
      ..color = const Color(0xFF1E293B)
      ..strokeWidth = 1;

    for (int i = 1; i <= 3; i++) {
      final y = size.height * (i / 4.0);
      canvas.drawLine(Offset(0, y), Offset(size.width, y), gridPaint);
    }

    const minBpm = 50.0;
    const maxBpm = 160.0;
    final threshY = size.height - ((105.0 - minBpm) / (maxBpm - minBpm)) * size.height;
    final threshPaint = Paint()
      ..color = const Color(0xFFF59E0B).withValues(alpha: 0.6)
      ..strokeWidth = 1.2;
    canvas.drawLine(Offset(0, threshY), Offset(size.width, threshY), threshPaint);

    if (points.length < 2) return;

    final path = Path();
    final fillPath = Path();
    final stepX = size.width / (points.length - 1);
    Offset lastPt = Offset.zero;

    for (int i = 0; i < points.length; i++) {
      final x = i * stepX;
      final norm = ((points[i] - minBpm) / (maxBpm - minBpm)).clamp(0.0, 1.0);
      final y = size.height - norm * size.height;
      final pt = Offset(x, y);
      if (i == 0) {
        path.moveTo(x, y);
        fillPath.moveTo(x, size.height);
        fillPath.lineTo(x, y);
      } else {
        path.lineTo(x, y);
        fillPath.lineTo(x, y);
      }
      lastPt = pt;
    }

    fillPath.lineTo(lastPt.dx, size.height);
    fillPath.close();

    final fillPaint = Paint()
      ..shader = LinearGradient(
        begin: Alignment.topCenter,
        end: Alignment.bottomCenter,
        colors: [
          lineColor.withValues(alpha: 0.35),
          lineColor.withValues(alpha: 0.02),
        ],
      ).createShader(Rect.fromLTWH(0, 0, size.width, size.height));

    canvas.drawPath(fillPath, fillPaint);

    final strokePaint = Paint()
      ..color = lineColor
      ..style = PaintingStyle.stroke
      ..strokeWidth = 3
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;

    canvas.drawPath(path, strokePaint);
    canvas.drawCircle(lastPt, 5, Paint()..color = Colors.white);
    canvas.drawCircle(lastPt, 3, Paint()..color = lineColor);
  }

  @override
  bool shouldRepaint(covariant _LiveVitalChartPainter oldDelegate) => true;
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