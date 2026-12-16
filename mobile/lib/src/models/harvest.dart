class Harvest {
  const Harvest({
    required this.id,
    required this.cycleId,
    required this.harvestDate,
    required this.grossWeightKg,
    required this.sortingLossKg,
    required this.moisturePercent,
    required this.qualityGrade,
    this.notes,
    this.syncStatus = 'PENDING_SYNC',
  });

  final String id;
  final String cycleId;
  final DateTime harvestDate;
  final double grossWeightKg;
  final double sortingLossKg;
  final double? moisturePercent;
  final String? qualityGrade;
  final String? notes;
  final String syncStatus;

  double get netWeightKg => grossWeightKg - sortingLossKg;

  factory Harvest.fromJson(Map<String, dynamic> json) => Harvest(
        id: json['id'].toString(),
        cycleId: json['cycleId'].toString(),
        harvestDate: DateTime.parse(json['harvestDate'].toString()),
        grossWeightKg: (json['grossWeightKg'] as num).toDouble(),
        sortingLossKg: (json['sortingLossKg'] as num?)?.toDouble() ?? 0,
        moisturePercent: (json['moisturePercent'] as num?)?.toDouble(),
        qualityGrade: json['qualityGrade'] as String?,
        notes: json['notes'] as String?,
      );
}

class YieldBalance {
  const YieldBalance({
    required this.netWeightKg,
    required this.netYieldKgPerHa,
    required this.netYieldTonsPerHa,
    required this.targetYieldKgPerHa,
    required this.variancePercent,
    required this.productionCost,
    required this.unitCostPerKg,
  });

  final double netWeightKg;
  final double netYieldKgPerHa;
  final double netYieldTonsPerHa;
  final double? targetYieldKgPerHa;
  final double? variancePercent;
  final double productionCost;
  final double? unitCostPerKg;

  factory YieldBalance.calculate({
    required List<Harvest> harvests,
    required double sownAreaHa,
    required double? targetYieldKgPerHa,
    required double productionCost,
  }) {
    final netWeight = harvests.fold<double>(
      0,
      (total, harvest) => total + harvest.netWeightKg,
    );
    final yieldKgPerHa =
        sownAreaHa > 0 ? netWeight / sownAreaHa : 0;
    return YieldBalance(
      netWeightKg: netWeight,
      netYieldKgPerHa: yieldKgPerHa,
      netYieldTonsPerHa: yieldKgPerHa / 1000,
      targetYieldKgPerHa: targetYieldKgPerHa,
      variancePercent: targetYieldKgPerHa != null && targetYieldKgPerHa > 0
          ? (yieldKgPerHa - targetYieldKgPerHa) /
              targetYieldKgPerHa *
              100
          : null,
      productionCost: productionCost,
      unitCostPerKg:
          netWeight > 0 ? productionCost / netWeight : null,
    );
  }
}
