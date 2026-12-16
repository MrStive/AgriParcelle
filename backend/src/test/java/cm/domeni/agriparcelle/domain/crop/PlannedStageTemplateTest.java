package cm.domeni.agriparcelle.domain.crop;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlannedStageTemplateTest {

  @Test
  void generateForCycleShouldProduceSevenOrderedStagesFromEt01ToEt07() {
    CropCycleId cycleId = new CropCycleId(UUID.randomUUID());
    LocalDate start = LocalDate.of(2026, 3, 1);

    List<CulturalStage> stages = PlannedStageTemplate.generateForCycle(cycleId, start, 120);

    assertThat(stages).hasSize(7);
    assertThat(stages)
        .extracting(CulturalStage::getCode)
        .containsExactly("ET-01", "ET-02", "ET-03", "ET-04", "ET-05", "ET-06", "ET-07");
    assertThat(stages)
        .extracting(CulturalStage::getStageOrder)
        .containsExactly(1, 2, 3, 4, 5, 6, 7);
    assertThat(stages)
        .extracting(CulturalStage::getStatus)
        .containsOnly(CulturalStageStatus.PENDING);

    assertThat(stages.get(0).getStartDate()).isEqualTo(start);
    assertThat(stages.get(6).getEndDate()).isEqualTo(start.plusDays(120));
    for (CulturalStage stage : stages) {
      assertThat(stage.getCropCycleId()).isEqualTo(cycleId);
      assertThat(stage.getStartDate()).isNotNull();
      assertThat(stage.getEndDate()).isNotNull();
      assertThat(stage.getEndDate()).isAfterOrEqualTo(stage.getStartDate());
      assertThat(stage.getNotes()).isNotBlank();
    }
  }
}
