package cm.domeni.agriparcelle.domain.farm;

import java.math.BigDecimal;
import lombok.Builder;

@Builder
public record FarmData(
    String name, String description, String region, String city, BigDecimal areaHectares) {}
