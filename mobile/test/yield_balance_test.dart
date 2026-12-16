import 'package:agriparcelle_mobile/src/models/harvest.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('YieldBalance.calculate', () {
    test('calculates net yield, target variance, and unit cost locally', () {
      final result = YieldBalance.calculate(
        harvests: [
          Harvest(
            id: 'one',
            cycleId: 'cycle',
            harvestDate: DateTime(2026, 6, 1),
            grossWeightKg: 1200,
            sortingLossKg: 200,
            moisturePercent: 12,
            qualityGrade: 'A',
          ),
          Harvest(
            id: 'two',
            cycleId: 'cycle',
            harvestDate: DateTime(2026, 6, 2),
            grossWeightKg: 400,
            sortingLossKg: 100,
            moisturePercent: null,
            qualityGrade: null,
          ),
        ],
        sownAreaHa: 0.5,
        targetYieldKgPerHa: 2000,
        productionCost: 300,
      );

      expect(result.netWeightKg, 1300);
      expect(result.netYieldKgPerHa, 2600);
      expect(result.netYieldTonsPerHa, 2.6);
      expect(result.variancePercent, 30);
      expect(result.unitCostPerKg, closeTo(300 / 1300, 0.000001));
    });

    test('does not report a unit cost without harvested weight', () {
      final result = YieldBalance.calculate(
        harvests: const [],
        sownAreaHa: 1,
        targetYieldKgPerHa: null,
        productionCost: 100,
      );

      expect(result.netYieldKgPerHa, 0);
      expect(result.variancePercent, isNull);
      expect(result.unitCostPerKg, isNull);
    });
  });
}
