package cm.domeni.agriparcelle.domain.parcel;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import java.math.BigDecimal;
import lombok.Builder;
import org.locationtech.jts.geom.Polygon;

@Builder
public record ParcelData(
    String name,
    CropType cropType,
    BigDecimal areaHectares,
    BigDecimal perimeterM,
    SoilType soilType,
    Polygon boundary,
    FarmId farmId) {}
