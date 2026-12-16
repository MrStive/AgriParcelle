package cm.domeni.agriparcelle.domain.harvest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.exception.InvalidCropCyclePayloadException;
import cm.domeni.agriparcelle.domain.exception.InvalidHarvestPayloadException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class YieldCalculatorTest {

  private static final BigDecimal TOLERANCE = new BigDecimal("0.01");

  @Test
  void computeNetWeightKgShouldSubtractSortingLossFromGrossWeight() {
    BigDecimal net =
        YieldCalculator.computeNetWeightKg(new BigDecimal("1250.500"), new BigDecimal("75.250"));
    assertThat(net).isCloseTo(new BigDecimal("1175.250"), within(TOLERANCE));

    BigDecimal netWithoutLoss = YieldCalculator.computeNetWeightKg(new BigDecimal("500.000"), null);
    assertThat(netWithoutLoss).isCloseTo(new BigDecimal("500.000"), within(TOLERANCE));
  }

  @Test
  void computeNetWeightKgShouldRejectInvalidWeights() {
    assertThatThrownBy(() -> YieldCalculator.computeNetWeightKg(BigDecimal.ZERO, BigDecimal.ZERO))
        .isInstanceOf(InvalidHarvestPayloadException.class);

    assertThatThrownBy(
            () ->
                YieldCalculator.computeNetWeightKg(
                    new BigDecimal("100.000"), new BigDecimal("-1.000")))
        .isInstanceOf(InvalidHarvestPayloadException.class);

    assertThatThrownBy(
            () ->
                YieldCalculator.computeNetWeightKg(
                    new BigDecimal("100.000"), new BigDecimal("100.001")))
        .isInstanceOf(InvalidHarvestPayloadException.class);
  }

  @Test
  void calculateShouldVerifyEveryYieldAndCostFormulaWithinPointZeroOne() {
    // Given: 2.5000 ha, target = 4500.00 kg/ha
    // Harvest 1: gross = 6200.000 kg, loss = 300.000 kg -> net = 5900.000 kg
    // Harvest 2: gross = 4800.000 kg, loss = 200.000 kg -> net = 4600.000 kg
    // Totals: gross = 11000.000 kg, loss = 500.000 kg, net = 10500.000 kg
    // Gross yield = 11000 / 2.5 = 4400.00 kg/ha
    // Net yield   = 10500 / 2.5 = 4200.00 kg/ha = 4.20 t/ha
    // Variance    = ((4200 - 4500) / 4500) * 100 = -6.6667 %
    // Costs       = (150000 + 210000) + (95000 + 70000) = 525000.00
    // Unit cost   = 525000 / 10500 = 50.00 /kg net
    BigDecimal sownAreaHa = new BigDecimal("2.5000");
    BigDecimal targetYield = new BigDecimal("4500.00");
    CropCycleId cycleId = new CropCycleId(UUID.randomUUID());

    List<Harvest> harvests =
        List.of(harvest(cycleId, "6200.000", "300.000"), harvest(cycleId, "4800.000", "200.000"));
    List<BigDecimal> stageCosts = List.of(new BigDecimal("150000.00"), new BigDecimal("210000.00"));
    List<BigDecimal> inputCosts = List.of(new BigDecimal("95000.00"), new BigDecimal("70000.00"));

    YieldMetrics metrics =
        YieldCalculator.calculate(sownAreaHa, targetYield, harvests, stageCosts, inputCosts);

    assertThat(metrics.harvestCount()).isEqualTo(2);
    assertThat(metrics.totalGrossWeightKg())
        .isCloseTo(new BigDecimal("11000.000"), within(TOLERANCE));
    assertThat(metrics.totalSortingLossKg())
        .isCloseTo(new BigDecimal("500.000"), within(TOLERANCE));
    assertThat(metrics.totalNetWeightKg())
        .isCloseTo(new BigDecimal("10500.000"), within(TOLERANCE));
    assertThat(metrics.grossYieldKgPerHa()).isCloseTo(new BigDecimal("4400.00"), within(TOLERANCE));
    assertThat(metrics.netYieldKgPerHa()).isCloseTo(new BigDecimal("4200.00"), within(TOLERANCE));
    assertThat(metrics.netYieldTonsPerHa()).isCloseTo(new BigDecimal("4.20"), within(TOLERANCE));
    assertThat(metrics.varianceVsTargetPercent())
        .isCloseTo(new BigDecimal("-6.67"), within(TOLERANCE));
    assertThat(metrics.totalStageCost()).isCloseTo(new BigDecimal("360000.00"), within(TOLERANCE));
    assertThat(metrics.totalInputCost()).isCloseTo(new BigDecimal("165000.00"), within(TOLERANCE));
    assertThat(metrics.totalProductionCost())
        .isCloseTo(new BigDecimal("525000.00"), within(TOLERANCE));
    assertThat(metrics.unitCostPerKg()).isCloseTo(new BigDecimal("50.00"), within(TOLERANCE));
  }

  @Test
  void calculateShouldHandleNonTerminatingDecimalsAndPositiveVarianceWithinPointZeroOne() {
    // 1.75 ha, target = 3000.00 kg/ha
    // gross = 6123.45 kg, loss = 211.15 kg -> net = 5912.30 kg
    // grossYield = 6123.45 / 1.75 = 3499.1143 kg/ha
    // netYield   = 5912.30 / 1.75 = 3378.4571 kg/ha = 3.3785 t/ha
    // variance   = ((3378.4571428571 - 3000) / 3000) * 100 = +12.6152 %
    // totalCost  = 412350.75 -> unitCost = 412350.75 / 5912.30 = 69.7446 /kg
    CropCycleId cycleId = new CropCycleId(UUID.randomUUID());
    YieldMetrics metrics =
        YieldCalculator.calculate(
            new BigDecimal("1.7500"),
            new BigDecimal("3000.00"),
            List.of(harvest(cycleId, "6123.450", "211.150")),
            List.of(new BigDecimal("250000.50")),
            List.of(new BigDecimal("162350.25")));

    assertThat(metrics.totalNetWeightKg()).isCloseTo(new BigDecimal("5912.30"), within(TOLERANCE));
    assertThat(metrics.grossYieldKgPerHa()).isCloseTo(new BigDecimal("3499.11"), within(TOLERANCE));
    assertThat(metrics.netYieldKgPerHa()).isCloseTo(new BigDecimal("3378.46"), within(TOLERANCE));
    assertThat(metrics.netYieldTonsPerHa()).isCloseTo(new BigDecimal("3.38"), within(TOLERANCE));
    assertThat(metrics.varianceVsTargetPercent())
        .isCloseTo(new BigDecimal("12.62"), within(TOLERANCE));
    assertThat(metrics.unitCostPerKg()).isCloseTo(new BigDecimal("69.74"), within(TOLERANCE));
  }

  @Test
  void calculateWhenNoHarvestsOrZeroNetWeightShouldReturnNullUnitCostAndNegativeHundredVariance() {
    YieldMetrics noHarvest =
        YieldCalculator.calculate(
            new BigDecimal("2.0000"),
            new BigDecimal("4000.00"),
            List.of(),
            List.of(new BigDecimal("50000.00")),
            List.of(new BigDecimal("25000.00")));

    assertThat(noHarvest.totalNetWeightKg()).isEqualByComparingTo("0.000");
    assertThat(noHarvest.netYieldKgPerHa()).isEqualByComparingTo("0.0000");
    assertThat(noHarvest.netYieldTonsPerHa()).isEqualByComparingTo("0.000000");
    assertThat(noHarvest.varianceVsTargetPercent())
        .isCloseTo(new BigDecimal("-100.00"), within(TOLERANCE));
    assertThat(noHarvest.totalProductionCost()).isEqualByComparingTo("75000.00");
    assertThat(noHarvest.unitCostPerKg()).isNull();
  }

  @Test
  void calculateWhenSownAreaIsInvalidShouldThrowInvalidCropCyclePayloadException() {
    assertThatThrownBy(
            () -> YieldCalculator.calculate(BigDecimal.ZERO, null, List.of(), List.of(), List.of()))
        .isInstanceOf(InvalidCropCyclePayloadException.class);
  }

  private static Harvest harvest(CropCycleId cycleId, String gross, String loss) {
    BigDecimal g = new BigDecimal(gross);
    BigDecimal l = new BigDecimal(loss);
    return Harvest.builder()
        .id(new HarvestId(UUID.randomUUID()))
        .cropCycleId(cycleId)
        .harvestDate(LocalDate.of(2026, 7, 15))
        .quantityKg(g)
        .sortingLossKg(l)
        .netWeightKg(g.subtract(l))
        .createdAt(Instant.parse("2026-07-15T10:00:00Z"))
        .build();
  }
}
