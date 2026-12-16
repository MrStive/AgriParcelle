class Crop {
  const Crop({
    required this.id,
    required this.name,
    this.code,
    this.variety,
    this.averageCycleDays,
    this.theoreticalYieldKgPerHa,
  });

  final String id;
  final String name;
  final String? code;
  final String? variety;
  final int? averageCycleDays;
  final double? theoreticalYieldKgPerHa;

  factory Crop.fromJson(Map<String, dynamic> json) => Crop(
        id: json['id'].toString(),
        name: json['name'] as String? ?? 'Culture',
        code: json['code'] as String?,
        variety: json['variety'] as String?,
        averageCycleDays: (json['averageCycleDays'] as num?)?.toInt(),
        theoreticalYieldKgPerHa:
            (json['theoreticalYieldKgPerHa'] as num?)?.toDouble(),
      );
}
