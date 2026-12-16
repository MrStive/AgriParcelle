import 'dart:io';

import 'package:geolocator/geolocator.dart';
import 'package:image/image.dart' as img;
import 'package:image_picker/image_picker.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';

class CapturedStagePhoto {
  const CapturedStagePhoto({
    required this.path,
    required this.capturedAt,
    required this.latitude,
    required this.longitude,
    required this.accuracyMeters,
  });

  final String path;
  final DateTime capturedAt;
  final double latitude;
  final double longitude;
  final double accuracyMeters;
}

class StagePhotoCapture {
  StagePhotoCapture({ImagePicker? picker}) : _picker = picker ?? ImagePicker();

  final ImagePicker _picker;

  Future<CapturedStagePhoto?> capture() async {
    final serviceEnabled = await Geolocator.isLocationServiceEnabled();
    if (!serviceEnabled) {
      throw const StagePhotoCaptureException(
        'Activez la localisation pour géolocaliser la photo.',
      );
    }

    var permission = await Geolocator.checkPermission();
    if (permission == LocationPermission.denied) {
      permission = await Geolocator.requestPermission();
    }
    if (permission == LocationPermission.denied ||
        permission == LocationPermission.deniedForever) {
      throw const StagePhotoCaptureException(
        'Autorisez la localisation pour joindre les coordonnées à la photo.',
      );
    }

    final picked = await _picker.pickImage(
      source: ImageSource.camera,
      preferredCameraDevice: CameraDevice.rear,
      maxWidth: 1800,
      maxHeight: 1800,
      imageQuality: 82,
    );
    if (picked == null) return null;
    final capturedAt = DateTime.now().toUtc();
    final location = await Geolocator.getCurrentPosition(
      locationSettings: const LocationSettings(
        accuracy: LocationAccuracy.best,
        timeLimit: Duration(seconds: 12),
      ),
    );
    if (!location.latitude.isFinite ||
        !location.longitude.isFinite ||
        location.latitude < -90 ||
        location.latitude > 90 ||
        location.longitude < -180 ||
        location.longitude > 180) {
      throw const StagePhotoCaptureException(
        'Le GPS a renvoyé des coordonnées invalides.',
      );
    }

    final bytes = await File(picked.path).readAsBytes();
    final decoded = img.decodeImage(bytes);
    if (decoded == null) {
      throw const StagePhotoCaptureException(
        'Impossible de décoder la photo capturée.',
      );
    }
    final resized = decoded.width > 1800 || decoded.height > 1800
        ? img.copyResize(
            decoded,
            width: decoded.width >= decoded.height ? 1800 : null,
            height: decoded.height > decoded.width ? 1800 : null,
          )
        : decoded;
    final compressed = img.encodeJpg(resized, quality: 78);

    final directory = await getApplicationSupportDirectory();
    final photoDirectory =
        Directory(p.join(directory.path, 'pending_stage_photos'));
    await photoDirectory.create(recursive: true);
    final destination = File(
      p.join(
        photoDirectory.path,
        'stage-${capturedAt.microsecondsSinceEpoch}.jpg',
      ),
    );
    await destination.writeAsBytes(compressed, flush: true);

    return CapturedStagePhoto(
      path: destination.path,
      capturedAt: capturedAt,
      latitude: location.latitude,
      longitude: location.longitude,
      accuracyMeters: location.accuracy,
    );
  }
}

class StagePhotoCaptureException implements Exception {
  const StagePhotoCaptureException(this.message);

  final String message;

  @override
  String toString() => message;
}
