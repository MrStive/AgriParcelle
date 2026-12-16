class CulturalStage {
  const CulturalStage({
    required this.id,
    required this.cycleId,
    required this.name,
    required this.occurredAt,
    required this.cost,
    required this.inputs,
    this.status = 'COMPLETED',
    this.description,
    this.photoPath,
    this.latitude,
    this.longitude,
    this.syncStatus = 'PENDING_SYNC',
  });

  final String id;
  final String cycleId;
  final String name;
  final DateTime occurredAt;
  final double cost;
  final List<Map<String, dynamic>> inputs;
  final String status;
  final String? description;
  final String? photoPath;
  final double? latitude;
  final double? longitude;
  final String syncStatus;

  factory CulturalStage.fromJson(Map<String, dynamic> json) => CulturalStage(
        id: json['id'].toString(),
        cycleId: json['cycleId'].toString(),
        name: json['name'] as String? ?? 'Étape',
        occurredAt: DateTime.tryParse(
              (json['performedDate'] ??
                      json['startDate'] ??
                      DateTime.now().toIso8601String())
                  .toString(),
            ) ??
            DateTime.now(),
        cost: (json['cost'] as num?)?.toDouble() ?? 0,
        inputs: (json['inputs'] as List?)
                ?.whereType<Map<String, dynamic>>()
                .toList(growable: false) ??
            const [],
        status: json['status'] as String? ?? 'PENDING',
        description: json['description'] as String?,
      );
}
