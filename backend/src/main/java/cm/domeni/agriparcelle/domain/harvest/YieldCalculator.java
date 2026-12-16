package cm.domeni.agriparcelle.domain.harvest;

import cm.domeni.agriparcelle.domain.exception.InvalidCropCyclePayloadException;
import cm.domeni.agriparcelle.domain.exception.InvalidHarvestPayloadException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Pure domain calculator implementing the strict agricultural yield and unit-cost formulas:
 *
 * <ul>
 *   <li>Net marketable weight (kg) = grossWeightKg - sortingLossKg
 *   <li>Gross yield (kg/ha) = sum(grossWeightKg) / sownAreaHa
 *   <li>Final net yield (kg/ha and t/ha) = sum(netWeightKg) / sownAreaHa (and / 1000 for t/ha)
 *   <li>Variance vs target (%) = ((actualNetYieldKgPerHa - target) / target) * 100
 *   <li>Unit cost (/kg net) = (sum(stageCosts) + sum(inputCosts)) / totalNetWeightKg
 * </ul>
 */
public final class YieldCalculator {
  private static final int INTERMEDIATE_SCALE = 10;
  private static final int WEIGHT_SCALE = 3;
  private static final int RATE_SCALE = 4;
  private static final int TONS_PER_HA_SCALE = 6;
  private static final int COST_SCALE = 2;
  private static final BigDecimal ONE_THOUSAND = BigDecimal.valueOf(1000);
  private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

  private YieldCalculator() {}

  public static BigDecimal computeNetWeightKg(
      BigDecimal grossWeightKg, @Nullable BigDecimal sortingLossKg) {
    if (grossWeightKg == null || grossWeightKg.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidHarvestPayloadException("grossWeightKg must be strictly positive");
    }
    BigDecimal loss = sortingLossKg != null ? sortingLossKg : BigDecimal.ZERO;
    if (loss.compareTo(BigDecimal.ZERO) < 0) {
      throw new InvalidHarvestPayloadException("sortingLossKg must not be negative");
    }
    if (loss.compareTo(grossWeightKg) > 0) {
      throw new InvalidHarvestPayloadException("sortingLossKg must not exceed grossWeightKg");
    }
    return grossWeightKg.subtract(loss).setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
  }

  public static YieldMetrics calculate(
      @Nullable BigDecimal sownAreaHa,
      @Nullable BigDecimal targetYieldKgPerHa,
      List<Harvest> harvests,
      List<BigDecimal> stageCosts,
      List<BigDecimal> inputCosts) {
    if (sownAreaHa == null || sownAreaHa.compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidCropCyclePayloadException("sownAreaHa must be strictly positive");
    }

    BigDecimal totalGross = BigDecimal.ZERO.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
    BigDecimal totalLoss = BigDecimal.ZERO.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
    BigDecimal totalNet = BigDecimal.ZERO.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);

    for (Harvest harvest : harvests) {
      BigDecimal gross = harvest.getGrossWeightKg();
      BigDecimal loss =
          harvest.getSortingLossKg() != null ? harvest.getSortingLossKg() : BigDecimal.ZERO;
      BigDecimal net = gross.subtract(loss);
      totalGross = totalGross.add(gross);
      totalLoss = totalLoss.add(loss);
      totalNet = totalNet.add(net);
    }

    totalGross = totalGross.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
    totalLoss = totalLoss.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);
    totalNet = totalNet.setScale(WEIGHT_SCALE, RoundingMode.HALF_UP);

    BigDecimal grossYieldKgPerHa = totalGross.divide(sownAreaHa, RATE_SCALE, RoundingMode.HALF_UP);
    BigDecimal exactNetYieldKgPerHa =
        totalNet.divide(sownAreaHa, INTERMEDIATE_SCALE, RoundingMode.HALF_UP);
    BigDecimal netYieldKgPerHa = exactNetYieldKgPerHa.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    BigDecimal netYieldTonsPerHa =
        totalNet.divide(sownAreaHa.multiply(ONE_THOUSAND), TONS_PER_HA_SCALE, RoundingMode.HALF_UP);

    BigDecimal varianceVsTargetPercent = null;
    if (targetYieldKgPerHa != null && targetYieldKgPerHa.compareTo(BigDecimal.ZERO) > 0) {
      varianceVsTargetPercent =
          exactNetYieldKgPerHa
              .subtract(targetYieldKgPerHa)
              .multiply(ONE_HUNDRED)
              .divide(targetYieldKgPerHa, RATE_SCALE, RoundingMode.HALF_UP);
    }

    BigDecimal totalStageCost = sumCosts(stageCosts);
    BigDecimal totalInputCost = sumCosts(inputCosts);
    BigDecimal totalProductionCost =
        totalStageCost.add(totalInputCost).setScale(COST_SCALE, RoundingMode.HALF_UP);

    BigDecimal unitCostPerKg = null;
    if (totalNet.compareTo(BigDecimal.ZERO) > 0) {
      unitCostPerKg = totalProductionCost.divide(totalNet, RATE_SCALE, RoundingMode.HALF_UP);
    }

    return new YieldMetrics(
        sownAreaHa.setScale(4, RoundingMode.HALF_UP),
        harvests.size(),
        totalGross,
        totalLoss,
        totalNet,
        grossYieldKgPerHa,
        netYieldKgPerHa,
        netYieldTonsPerHa,
        targetYieldKgPerHa,
        varianceVsTargetPercent,
        totalStageCost,
        totalInputCost,
        totalProductionCost,
        unitCostPerKg);
  }

  private static BigDecimal sumCosts(List<BigDecimal> costs) {
    BigDecimal sum = BigDecimal.ZERO;
    for (BigDecimal cost : costs) {
      if (cost != null) {
        sum = sum.add(cost);
      }
    }
    return sum.setScale(COST_SCALE, RoundingMode.HALF_UP);
  }
}
