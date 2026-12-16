class CropCycle {
  const CropCycle({
    required this.id,
    required this.parcelId,
    required this.cropId,
    required this.cropName,
    required this.season,
    required this.startDate,
    required this.sownAreaHa,
    required this.stages,
    this.variety,
    this.endDate,
    this.yieldTargetKgPerHa,
    this.expectedYieldKg,
    this.syncStatus = 'SYNCED',
  });

  final String id;
  final String parcelId;
  final String cropId;
  final String cropName;
  final String season;
  final DateTime startDate;
  final DateTime? endDate;
  final String? variety;
  final double sownAreaHa;
  final double? yieldTargetKgPerHa;
  final double? expectedYieldKg;
  final List<Map<String, dynamic>> stages;
  final String syncStatus;

  factory CropCycle.fromJson(
    Map<String, dynamic> json, {
    String? localId,
    String syncStatus = 'SYNCED',
  }) {
    final stages = json['stages'];
    return CropCycle(
      id: localId ?? json['id'].toString(),
      parcelId: json['parcelId'].toString(),
      cropId: json['cropId'].toString(),
      cropName: json['cropName'] as String? ?? 'Culture',
      season: json['season'] as String? ?? '',
      startDate: DateTime.parse(json['startDate'].toString()),
      endDate: json['endDate'] == null
          ? null
          : DateTime.tryParse(json['endDate'].toString()),
      variety: json['variety'] as String?,
      sownAreaHa: (json['sownAreaHa'] as num?)?.toDouble() ?? 0,
      yieldTargetKgPerHa:
          (json['yieldTargetKgPerHa'] as num?)?.toDouble(),
      expectedYieldKg: (json['expectedYieldKg'] as num?)?.toDouble(),
      stages: stages is List
          ? stages.whereType<Map<String, dynamic>>().toList(growable: false)
          : const [],
      syncStatus: syncStatus,
    );
  }
}
