import 'package:agriparcelle_mobile/src/models/parcel.dart';
import 'package:agriparcelle_mobile/src/utils/polygon_area.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('calculates approximate local area for 1 ha and 100 m² squares', () {
    const oneHectareSquare = [
      GeoPoint(0, 0),
      GeoPoint(0, 0.000898315),
      GeoPoint(0.000898315, 0.000898315),
      GeoPoint(0.000898315, 0),
      GeoPoint(0, 0),
    ];
    expect(polygonAreaSquareMeters(oneHectareSquare), closeTo(10000, 100));

    const smallSquare = [
      GeoPoint(0, 0),
      GeoPoint(0, 0.0000898315),
      GeoPoint(0.0000898315, 0.0000898315),
      GeoPoint(0.0000898315, 0),
      GeoPoint(0, 0),
    ];
    expect(polygonAreaSquareMeters(smallSquare), closeTo(100, 2));
    expect(polygonAreaSquareMeters(const [GeoPoint(0, 0), GeoPoint(0, 1)]), 0);
  });

  test('rejects GPS accuracy worse than 10 metres', () {
    expect(isGpsAccuracyAcceptable(10), isTrue);
    expect(isGpsAccuracyAcceptable(10.01), isFalse);
    expect(isGpsAccuracyAcceptable(-1), isFalse);
    expect(isGpsAccuracyAcceptable(double.infinity), isFalse);
  });
}
