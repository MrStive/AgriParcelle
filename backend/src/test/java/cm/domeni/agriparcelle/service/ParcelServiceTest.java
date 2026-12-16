package cm.domeni.agriparcelle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelPayloadException;
import cm.domeni.agriparcelle.domain.exception.ParcelOverlapException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelData;
import cm.domeni.agriparcelle.domain.parcel.ParcelFactory;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdateData;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdater;
import cm.domeni.agriparcelle.domain.user.UserRole;
import cm.domeni.agriparcelle.security.CurrentUser;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.ParcelMapper;
import cm.domeni.generated.agriparcelle.dto.CreateParcelDTO;
import cm.domeni.generated.agriparcelle.dto.CropTypeDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureCollectionDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonPolygonDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelPropertiesDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelStatusDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateParcelDTO;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ParcelServiceTest {
  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  @Mock private ParcelFactory parcelFactory;
  @Mock private ParcelFetcher parcelFetcher;
  @Mock private ParcelUpdater parcelUpdater;
  @Mock private ParcelMapper parcelMapper;
  @Mock private TenantContext tenantContext;
  @Mock private FarmFetcher farmFetcher;

  @InjectMocks private ParcelService parcelService;

  @Test
  void createParcelShouldReturnCreatedParcelId() {
    CreateParcelDTO input = createPayload();
    ParcelData mappedData = parcelData();
    UUID expectedId = UUID.randomUUID();
    Parcel createdParcel = new Parcel();
    createdParcel.setId(new ParcelId(expectedId));

    UUID farmId = UUID.randomUUID();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    given(tenantContext.resolveFarmId(null)).willReturn(new FarmId(farmId));
    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input)).willReturn(mappedData);
    given(parcelFetcher.findOverlappingParcelId(new FarmId(farmId), mappedData.boundary(), null))
        .willReturn(Optional.empty());
    given(parcelFactory.create(any(ParcelData.class))).willReturn(createdParcel);

    UUID result = parcelService.createParcel(input);

    assertThat(result).isEqualTo(expectedId);
    then(tenantContext).should().assertCanRead(farm);
    then(parcelMapper).should().map(input);
    then(parcelFetcher)
        .should()
        .findOverlappingParcelId(new FarmId(farmId), mappedData.boundary(), null);
    then(parcelFactory).should().create(any(ParcelData.class));
  }

  @Test
  void createParcelInFarmShouldReturnCreatedParcelId() {
    UUID farmId = UUID.randomUUID();
    UUID expectedId = UUID.randomUUID();
    CreateParcelDTO input = createPayload();
    ParcelData mappedData = parcelData();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    Parcel createdParcel = new Parcel();
    createdParcel.setId(new ParcelId(expectedId));

    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input)).willReturn(mappedData);
    given(parcelFetcher.findOverlappingParcelId(new FarmId(farmId), mappedData.boundary(), null))
        .willReturn(Optional.empty());
    given(parcelFactory.create(any(ParcelData.class))).willReturn(createdParcel);

    UUID result = parcelService.createParcelInFarm(farmId, input);

    assertThat(result).isEqualTo(expectedId);
    then(tenantContext).should().assertCanRead(farm);
    then(parcelFactory).should().create(any(ParcelData.class));
  }

  @Test
  void createParcelInFarmWhenOverlapDetectedShouldThrowParcelOverlapException() {
    UUID farmId = UUID.randomUUID();
    UUID conflictingId = UUID.randomUUID();
    CreateParcelDTO input = createPayload();
    ParcelData mappedData = parcelData();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();

    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input)).willReturn(mappedData);
    given(parcelFetcher.findOverlappingParcelId(new FarmId(farmId), mappedData.boundary(), null))
        .willReturn(Optional.of(new ParcelId(conflictingId)));

    assertThatThrownBy(() -> parcelService.createParcelInFarm(farmId, input))
        .isInstanceOf(ParcelOverlapException.class)
        .satisfies(
            exception ->
                assertThat(((ParcelOverlapException) exception).getConflictingParcelId())
                    .isEqualTo(conflictingId));

    verifyNoInteractions(parcelFactory);
  }

  @Test
  void createParcelWhenPayloadIsNullShouldThrowInvalidParcelPayloadException() {
    assertThatThrownBy(() -> parcelService.createParcel(null))
        .isInstanceOf(InvalidParcelPayloadException.class)
        .hasMessage("create parcel payload is required");

    verifyNoInteractions(parcelMapper);
    verifyNoInteractions(parcelFactory);
    verifyNoInteractions(parcelFetcher);
  }

  @Test
  void createParcelWhenMapperReturnsNullShouldThrowInvalidParcelPayloadException() {
    UUID farmId = UUID.randomUUID();
    CreateParcelDTO input = createPayload();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    given(tenantContext.resolveFarmId(null)).willReturn(new FarmId(farmId));
    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input)).willReturn(null);

    assertThatThrownBy(() -> parcelService.createParcel(input))
        .isInstanceOf(InvalidParcelPayloadException.class)
        .hasMessage("create parcel payload is invalid");

    verifyNoInteractions(parcelFactory);
  }

  @Test
  void createParcelWhenNameIsBlankShouldThrowInvalidParcelPayloadException() {
    UUID farmId = UUID.randomUUID();
    CreateParcelDTO input = createPayload();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    given(tenantContext.resolveFarmId(null)).willReturn(new FarmId(farmId));
    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input))
        .willReturn(
            ParcelData.builder()
                .name(" ")
                .cropType(CropType.MAIZE)
                .areaHectares(new BigDecimal("12.5"))
                .boundary(square())
                .build());

    assertThatThrownBy(() -> parcelService.createParcel(input))
        .isInstanceOf(InvalidParcelPayloadException.class)
        .hasMessage("create parcel payload is invalid");

    verifyNoInteractions(parcelFactory);
  }

  @Test
  void createParcelWhenBoundaryIsNullShouldThrowInvalidParcelPayloadException() {
    UUID farmId = UUID.randomUUID();
    CreateParcelDTO input = createPayload();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    given(tenantContext.resolveFarmId(null)).willReturn(new FarmId(farmId));
    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input))
        .willReturn(
            ParcelData.builder()
                .name("Parcelle")
                .cropType(CropType.MAIZE)
                .areaHectares(new BigDecimal("12.5"))
                .boundary(null)
                .build());

    assertThatThrownBy(() -> parcelService.createParcel(input))
        .isInstanceOf(InvalidParcelPayloadException.class)
        .hasMessage("parcel boundary must be a valid polygon");

    verifyNoInteractions(parcelFactory);
  }

  @Test
  void createParcelWhenBoundaryHasWrongSridShouldThrowInvalidParcelGeometryException() {
    UUID farmId = UUID.randomUUID();
    CreateParcelDTO input = createPayload();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    GeometryFactory wrongSridFactory = new GeometryFactory(new PrecisionModel(), 3857);
    Polygon wrongSridPolygon =
        wrongSridFactory.createPolygon(
            new Coordinate[] {
              new Coordinate(0, 0),
              new Coordinate(1, 0),
              new Coordinate(1, 1),
              new Coordinate(0, 1),
              new Coordinate(0, 0)
            });

    given(tenantContext.resolveFarmId(null)).willReturn(new FarmId(farmId));
    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelMapper.map(input))
        .willReturn(
            ParcelData.builder()
                .name("Parcelle")
                .cropType(CropType.MAIZE)
                .boundary(wrongSridPolygon)
                .build());

    assertThatThrownBy(() -> parcelService.createParcel(input))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessageContaining("4326");

    verifyNoInteractions(parcelFactory);
  }

  @Test
  void fetchParcelsByFarmShouldReturnGeoJsonFeatureCollection() {
    UUID farmId = UUID.randomUUID();
    UUID parcelId = UUID.randomUUID();
    Farm farm = Farm.builder().id(new FarmId(farmId)).build();
    Polygon boundary = square();
    Parcel parcel = Parcel.builder().id(new ParcelId(parcelId)).boundary(boundary).build();
    GeoJsonPolygonDTO geoJson = new GeoJsonPolygonDTO().type(GeoJsonPolygonDTO.TypeEnum.POLYGON);
    ParcelPropertiesDTO properties = new ParcelPropertiesDTO().id(parcelId).name("Parcelle A");

    given(farmFetcher.getById(farmId)).willReturn(farm);
    given(parcelFetcher.loadParcelsByFarm(new FarmId(farmId))).willReturn(List.of(parcel));
    given(parcelMapper.map(boundary)).willReturn(geoJson);
    given(parcelMapper.mapProperties(parcel)).willReturn(properties);

    GeoJsonFeatureCollectionDTO result = parcelService.fetchParcelsByFarm(farmId);

    assertThat(result.getType()).isEqualTo(GeoJsonFeatureCollectionDTO.TypeEnum.FEATURE_COLLECTION);
    assertThat(result.getFeatures())
        .singleElement()
        .satisfies(
            feature -> {
              assertThat(feature.getId()).isEqualTo(parcelId);
              assertThat(feature.getGeometry()).isSameAs(geoJson);
              assertThat(feature.getProperties()).isSameAs(properties);
            });
    then(tenantContext).should().assertCanRead(farm);
  }

  @Test
  void patchParcelMetadataOnlyShouldSkipOverlapCheckAndUpdate() {
    UUID parcelId = UUID.randomUUID();
    Parcel parcel =
        Parcel.builder().id(new ParcelId(parcelId)).farmId(new FarmId(UUID.randomUUID())).build();
    UpdateParcelDTO request =
        new UpdateParcelDTO().name("Nouveau nom").status(ParcelStatusDTO.FALLOW);
    ParcelUpdateData mappedUpdate =
        ParcelUpdateData.builder().name("Nouveau nom").status(ParcelStatus.FALLOW).build();
    ParcelDTO expectedDto = new ParcelDTO().id(parcelId).name("Nouveau nom");

    given(tenantContext.isAdmin()).willReturn(true);
    given(parcelFetcher.getById(parcelId)).willReturn(parcel);
    given(parcelMapper.map(request)).willReturn(mappedUpdate);
    given(parcelUpdater.update(parcel, mappedUpdate)).willReturn(parcel);
    given(parcelMapper.map(parcel)).willReturn(expectedDto);

    ParcelDTO result = parcelService.patchParcel(parcelId, request);

    assertThat(result).isSameAs(expectedDto);
    then(parcelFetcher).should(never()).findOverlappingParcelId(any(), any(), any());
    then(parcelUpdater).should().update(parcel, mappedUpdate);
  }

  @Test
  void patchParcelWithBoundaryShouldExcludeSelfFromOverlapCheck() {
    UUID parcelId = UUID.randomUUID();
    FarmId farmId = new FarmId(UUID.randomUUID());
    Polygon newBoundary = square();
    Parcel parcel = Parcel.builder().id(new ParcelId(parcelId)).farmId(farmId).build();
    UpdateParcelDTO request = new UpdateParcelDTO();
    ParcelUpdateData mappedUpdate = ParcelUpdateData.builder().boundary(newBoundary).build();
    ParcelDTO expectedDto = new ParcelDTO().id(parcelId);

    given(tenantContext.isAdmin()).willReturn(true);
    given(parcelFetcher.getById(parcelId)).willReturn(parcel);
    given(parcelMapper.map(request)).willReturn(mappedUpdate);
    given(parcelFetcher.findOverlappingParcelId(farmId, newBoundary, new ParcelId(parcelId)))
        .willReturn(Optional.empty());
    given(parcelUpdater.update(parcel, mappedUpdate)).willReturn(parcel);
    given(parcelMapper.map(parcel)).willReturn(expectedDto);

    ParcelDTO result = parcelService.patchParcel(parcelId, request);

    assertThat(result).isSameAs(expectedDto);
    then(parcelFetcher)
        .should()
        .findOverlappingParcelId(eq(farmId), eq(newBoundary), eq(new ParcelId(parcelId)));
  }

  @Test
  void patchParcelWhenNameIsBlankShouldThrowInvalidParcelPayloadException() {
    UUID parcelId = UUID.randomUUID();
    Parcel parcel = Parcel.builder().id(new ParcelId(parcelId)).build();
    UpdateParcelDTO request = new UpdateParcelDTO().name("   ");
    ParcelUpdateData mappedUpdate = ParcelUpdateData.builder().name("   ").build();

    given(tenantContext.isAdmin()).willReturn(true);
    given(parcelFetcher.getById(parcelId)).willReturn(parcel);
    given(parcelMapper.map(request)).willReturn(mappedUpdate);

    assertThatThrownBy(() -> parcelService.patchParcel(parcelId, request))
        .isInstanceOf(InvalidParcelPayloadException.class)
        .hasMessage("parcel name must not be blank");

    verifyNoInteractions(parcelUpdater);
  }

  @Test
  void deleteParcelShouldDelegateToUpdater() {
    UUID parcelId = UUID.randomUUID();
    Parcel parcel = Parcel.builder().id(new ParcelId(parcelId)).build();
    given(tenantContext.isAdmin()).willReturn(true);
    given(parcelFetcher.getById(parcelId)).willReturn(parcel);

    parcelService.deleteParcel(parcelId);

    then(parcelUpdater).should().delete(parcel);
  }

  @Test
  void fetchAllParcelsShouldReturnMappedDtos() {
    Parcel first = new Parcel();
    first.setId(new ParcelId(UUID.randomUUID()));
    Parcel second = new Parcel();
    second.setId(new ParcelId(UUID.randomUUID()));
    ParcelDTO firstDto = new ParcelDTO().id(UUID.randomUUID()).name("first");
    ParcelDTO secondDto = new ParcelDTO().id(UUID.randomUUID()).name("second");

    given(tenantContext.currentUser())
        .willReturn(
            new CurrentUser(UUID.randomUUID(), "admin@agriparcelle.cm", UserRole.ADMIN, null));
    given(parcelFetcher.loadAllParcels()).willReturn(List.of(first, second));
    given(parcelMapper.map(first)).willReturn(firstDto);
    given(parcelMapper.map(second)).willReturn(secondDto);

    List<ParcelDTO> result = parcelService.fetchAllParcels();

    assertThat(result).containsExactly(firstDto, secondDto);
    then(parcelFetcher).should().loadAllParcels();
    verifyNoInteractions(parcelFactory);
  }

  @Test
  void fetchAllParcelsWhenEmptyShouldReturnEmptyList() {
    given(tenantContext.currentUser())
        .willReturn(
            new CurrentUser(UUID.randomUUID(), "admin@agriparcelle.cm", UserRole.ADMIN, null));
    given(parcelFetcher.loadAllParcels()).willReturn(List.of());

    assertThat(parcelService.fetchAllParcels()).isEmpty();
    verifyNoInteractions(parcelMapper);
  }

  @Test
  void getByParcelIdShouldReturnMappedDto() {
    UUID parcelId = UUID.randomUUID();
    Parcel parcel = new Parcel();
    ParcelDTO expected = new ParcelDTO().id(parcelId).name("Parcelle");

    given(tenantContext.isAdmin()).willReturn(true);
    given(parcelFetcher.getById(parcelId)).willReturn(parcel);
    given(parcelMapper.map(parcel)).willReturn(expected);

    assertThat(parcelService.getByParcelId(parcelId)).isSameAs(expected);
    then(parcelFetcher).should().getById(parcelId);
    verifyNoInteractions(parcelFactory);
  }

  private CreateParcelDTO createPayload() {
    return new CreateParcelDTO()
        .name("Parcelle Manguier")
        .cropType(CropTypeDTO.MAIZE)
        .areaHectares(218.5)
        .boundary(
            new GeoJsonPolygonDTO()
                .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
                .coordinates(
                    List.of(
                        List.of(
                            List.of(11.49, 3.86),
                            List.of(11.505, 3.86),
                            List.of(11.505, 3.872),
                            List.of(11.49, 3.872),
                            List.of(11.49, 3.86)))));
  }

  private ParcelData parcelData() {
    return ParcelData.builder()
        .name("Parcelle Manguier")
        .cropType(CropType.MAIZE)
        .areaHectares(new BigDecimal("218.5"))
        .boundary(square())
        .build();
  }

  private Polygon square() {
    return GEOMETRY_FACTORY.createPolygon(
        new Coordinate[] {
          new Coordinate(11.49, 3.86),
          new Coordinate(11.505, 3.86),
          new Coordinate(11.505, 3.872),
          new Coordinate(11.49, 3.872),
          new Coordinate(11.49, 3.86)
        });
  }
}
