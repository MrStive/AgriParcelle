class Farm {
  const Farm({
    required this.id,
    required this.name,
    this.description,
    this.region,
    this.city,
    this.areaHectares,
    this.ownerId,
  });

  final String id;
  final String name;
  final String? description;
  final String? region;
  final String? city;
  final double? areaHectares;
  final String? ownerId;

  factory Farm.fromJson(Map<String, dynamic> json) => Farm(
        id: json['id'].toString(),
        name: json['name'] as String? ?? 'Exploitation sans nom',
        description: json['description'] as String?,
        region: json['region'] as String?,
        city: json['city'] as String?,
        areaHectares: (json['areaHa'] as num?)?.toDouble(),
        ownerId: json['ownerId'] as String?,
      );
}
