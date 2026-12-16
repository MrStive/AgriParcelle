import 'dart:math' as math;

import '../models/parcel.dart';

double polygonAreaSquareMeters(List<GeoPoint> points) {
  if (points.length < 3) return 0;

  const earthRadiusMeters = 6371008.8;
  final originLatitude = points.first.latitude * 0.017453292519943295;
  final projected = points.map((point) {
    final latitude = point.latitude * 0.017453292519943295;
    final longitude = point.longitude * 0.017453292519943295;
    return (
      x: earthRadiusMeters * longitude * math.cos(originLatitude),
      y: earthRadiusMeters * latitude,
    );
  }).toList(growable: false);

  var twiceArea = 0.0;
  for (var index = 0; index < projected.length; index++) {
    final current = projected[index];
    final next = projected[(index + 1) % projected.length];
    twiceArea += current.x * next.y - next.x * current.y;
  }
  return twiceArea.abs() / 2;
}

bool isGpsAccuracyAcceptable(double accuracyMeters) =>
    accuracyMeters.isFinite && accuracyMeters >= 0 && accuracyMeters <= 10;
