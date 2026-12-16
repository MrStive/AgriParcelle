class GeoPoint {
  const GeoPoint(this.latitude, this.longitude);

  final double latitude;
  final double longitude;
}

class Parcel {
  const Parcel({
    required this.id,
    required this.farmId,
    required this.name,
    required this.areaHectares,
    required this.boundary,
    this.remoteId,
    this.cropType,
    this.parcelStatus = 'ACTIVE',
    this.syncStatus = 'SYNCED',
    this.soilType,
    this.perimeterMeters,
  });

  final String id;
  final String? remoteId;
  final String farmId;
  final String name;
  final String? cropType;
  final String parcelStatus;
  final String syncStatus;
  final String? soilType;
  final double areaHectares;
  final double? perimeterMeters;
  final List<GeoPoint> boundary;
}
