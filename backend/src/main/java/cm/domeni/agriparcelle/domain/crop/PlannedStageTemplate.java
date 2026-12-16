package cm.domeni.agriparcelle.domain.crop;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Standard agronomic stage templates (ET-01 to ET-07) generated automatically when a crop cycle is
 * registered on a parcel, scaled proportionally to the cycle duration.
 */
public enum PlannedStageTemplate {
  ET_01(
      "ET-01",
      1,
      "Préparation du sol",
      0.00,
      0.10,
      "Défrichage, labour, nettoyage et préparation du lit de semence"),
  ET_02(
      "ET-02",
      2,
      "Semis / Plantation",
      0.10,
      0.18,
      "Mise en terre des semences ou du matériel végétal sélectionné"),
  ET_03(
      "ET-03",
      3,
      "Fertilisation de fond",
      0.18,
      0.30,
      "Apport d'engrais organique ou minéral de démarrage"),
  ET_04(
      "ET-04",
      4,
      "Sarclage et désherbage",
      0.30,
      0.50,
      "Contrôle mécanique ou manuel des adventices et buttage"),
  ET_05(
      "ET-05",
      5,
      "Traitement phytosanitaire",
      0.50,
      0.70,
      "Surveillance sanitaire et protection contre ravageurs et maladies"),
  ET_06(
      "ET-06",
      6,
      "Fertilisation d'entretien",
      0.70,
      0.88,
      "Apport de couverture et suivi du développement végétatif"),
  ET_07(
      "ET-07",
      7,
      "Récolte et post-récolte",
      0.88,
      1.00,
      "Récolte à maturité, tri, séchage et conditionnement");

  private final String code;
  private final int stageOrder;
  private final String label;
  private final double startRatio;
  private final double endRatio;
  private final String defaultDescription;

  PlannedStageTemplate(
      String code,
      int stageOrder,
      String label,
      double startRatio,
      double endRatio,
      String defaultDescription) {
    this.code = code;
    this.stageOrder = stageOrder;
    this.label = label;
    this.startRatio = startRatio;
    this.endRatio = endRatio;
    this.defaultDescription = defaultDescription;
  }

  public String code() {
    return code;
  }

  public int stageOrder() {
    return stageOrder;
  }

  public String label() {
    return label;
  }

  public String defaultDescription() {
    return defaultDescription;
  }

  public static List<CulturalStage> generateForCycle(
      CropCycleId cycleId, LocalDate cycleStartDate, int durationDays) {
    int effectiveDuration = Math.max(durationDays, 7);
    List<CulturalStage> stages = new ArrayList<>(values().length);
    for (PlannedStageTemplate template : values()) {
      long startOffset = Math.round(effectiveDuration * template.startRatio);
      long endOffset = Math.max(startOffset, Math.round(effectiveDuration * template.endRatio));
      stages.add(
          CulturalStage.builder()
              .id(new CulturalStageId())
              .cropCycleId(cycleId)
              .code(template.code)
              .name(template.label)
              .stageOrder(template.stageOrder)
              .startDate(cycleStartDate.plusDays(startOffset))
              .endDate(cycleStartDate.plusDays(endOffset))
              .status(CulturalStageStatus.PENDING)
              .notes(template.defaultDescription)
              .build());
    }
    return stages;
  }
}
