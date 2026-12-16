package cm.domeni.agriparcelle.domain.harvest;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

public record YieldMetrics(
    BigDecimal sownAreaHa,
    int harvestCount,
    BigDecimal totalGrossWeightKg,
    BigDecimal totalSortingLossKg,
    BigDecimal totalNetWeightKg,
    BigDecimal grossYieldKgPerHa,
    BigDecimal netYieldKgPerHa,
    BigDecimal netYieldTonsPerHa,
    @Nullable BigDecimal targetYieldKgPerHa,
    @Nullable BigDecimal varianceVsTargetPercent,
    BigDecimal totalStageCost,
    BigDecimal totalInputCost,
    BigDecimal totalProductionCost,
    @Nullable BigDecimal unitCostPerKg) {}
