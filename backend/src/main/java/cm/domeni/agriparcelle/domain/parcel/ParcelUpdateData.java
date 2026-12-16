package cm.domeni.agriparcelle.domain.parcel;

import lombok.Builder;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Polygon;

@Builder
public record ParcelUpdateData(
    @Nullable String name,
    @Nullable CropType cropType,
    @Nullable ParcelStatus status,
    @Nullable SoilType soilType,
    @Nullable Polygon boundary) {}
