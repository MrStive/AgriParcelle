package cm.domeni.agriparcelle.api;

import static io.restassured.module.mockmvc.RestAssuredMockMvc.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cm.domeni.agriparcelle.service.ParcelService;
import cm.domeni.generated.agriparcelle.dto.CreateParcelDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureCollectionDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateParcelDTO;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;

@ExtendWith(MockitoExtension.class)
class ParcelResourceTest {
  @Mock private ParcelService parcelService;

  @Test
  void fetchAllParcelsTest() {
    ParcelDTO first = new ParcelDTO().id(UUID.randomUUID()).name("first");
    ParcelDTO second = new ParcelDTO().id(UUID.randomUUID()).name("second");
    when(parcelService.fetchAllParcels()).thenReturn(List.of(first, second));

    // spotless:off
    var parcels =
        given()
            .standaloneSetup(new ParcelResource(parcelService))
            .when()
            .get("/api/v1/parcels")
            .then()
            .statusCode(200)
            .extract().body().jsonPath().getList("$", ParcelDTO.class);
    // spotless:on

    assertThat(parcels).hasSize(2).containsExactly(first, second);
  }

  @Test
  void fetchParcelByIdTest() {
    UUID parcelId = UUID.randomUUID();
    ParcelDTO expected = new ParcelDTO().id(parcelId).name("Parcelle Manguier");
    when(parcelService.getByParcelId(parcelId)).thenReturn(expected);

    // spotless:off
    ParcelDTO result =
        given()
            .standaloneSetup(new ParcelResource(parcelService))
            .when()
            .get("/api/v1/parcels/{parcelId}", parcelId)
            .then()
            .statusCode(200)
            .extract().body().as(ParcelDTO.class);
    // spotless:on

    assertThat(result).isEqualTo(expected);
  }

  @Test
  void createParcelTest() {
    UUID expectedId = UUID.randomUUID();
    when(parcelService.createParcel(any(CreateParcelDTO.class))).thenReturn(expectedId);

    // spotless:off
    CreationResponseDTO created =
        given()
            .standaloneSetup(new ParcelResource(parcelService))
            .contentType(MediaType.APPLICATION_JSON_VALUE)
            .body(
                """
                {
                  "name": "Parcelle Manguier",
                  "cropType": "MAIZE",
                  "areaHectares": 218.5,
                  "boundary": {
                    "type": "Polygon",
                    "coordinates": [[[11.49,3.86],[11.505,3.86],[11.505,3.872],[11.49,3.872],[11.49,3.86]]]
                  }
                }
                """)
            .when()
            .post("/api/v1/parcels")
            .then()
            .statusCode(201)
            .extract().body().as(CreationResponseDTO.class);
    // spotless:on

    assertThat(created.getNewId()).isEqualTo(expectedId);
  }

  @Test
  void createParcelInFarmTest() {
    UUID farmId = UUID.randomUUID();
    UUID expectedId = UUID.randomUUID();
    when(parcelService.createParcelInFarm(eq(farmId), any(CreateParcelDTO.class)))
        .thenReturn(expectedId);

    // spotless:off
    CreationResponseDTO created =
        given()
            .standaloneSetup(new ParcelResource(parcelService))
            .contentType(MediaType.APPLICATION_JSON_VALUE)
            .body(
                """
                {
                  "name": "Parcelle Ferme",
                  "cropType": "COCOA",
                  "boundary": {
                    "type": "Polygon",
                    "coordinates": [[[11.49,3.86],[11.505,3.86],[11.505,3.872],[11.49,3.872],[11.49,3.86]]]
                  }
                }
                """)
            .when()
            .post("/api/v1/farms/{farmId}/parcels", farmId)
            .then()
            .statusCode(201)
            .extract().body().as(CreationResponseDTO.class);
    // spotless:on

    assertThat(created.getNewId()).isEqualTo(expectedId);
  }

  @Test
  void fetchParcelsByFarmTest() {
    UUID farmId = UUID.randomUUID();
    UUID parcelId = UUID.randomUUID();
    GeoJsonFeatureCollectionDTO collection =
        new GeoJsonFeatureCollectionDTO()
            .type(GeoJsonFeatureCollectionDTO.TypeEnum.FEATURE_COLLECTION)
            .features(
                List.of(
                    new GeoJsonFeatureDTO().type(GeoJsonFeatureDTO.TypeEnum.FEATURE).id(parcelId)));
    when(parcelService.fetchParcelsByFarm(farmId)).thenReturn(collection);

    // spotless:off
    GeoJsonFeatureCollectionDTO result =
        given()
            .standaloneSetup(new ParcelResource(parcelService))
            .when()
            .get("/api/v1/farms/{farmId}/parcels", farmId)
            .then()
            .statusCode(200)
            .extract().body().as(GeoJsonFeatureCollectionDTO.class);
    // spotless:on

    assertThat(result.getType()).isEqualTo(GeoJsonFeatureCollectionDTO.TypeEnum.FEATURE_COLLECTION);
    assertThat(result.getFeatures()).hasSize(1);
    assertThat(result.getFeatures().get(0).getId()).isEqualTo(parcelId);
  }

  @Test
  void patchParcelTest() {
    UUID parcelId = UUID.randomUUID();
    ParcelDTO updated = new ParcelDTO().id(parcelId).name("Parcelle Modifiée");
    when(parcelService.patchParcel(eq(parcelId), any(UpdateParcelDTO.class))).thenReturn(updated);

    // spotless:off
    ParcelDTO result =
        given()
            .standaloneSetup(new ParcelResource(parcelService))
            .contentType(MediaType.APPLICATION_JSON_VALUE)
            .body("""
                {"name": "Parcelle Modifiée", "status": "FALLOW"}
                """)
            .when()
            .patch("/api/v1/parcels/{parcelId}", parcelId)
            .then()
            .statusCode(200)
            .extract().body().as(ParcelDTO.class);
    // spotless:on

    assertThat(result).isEqualTo(updated);
  }

  @Test
  void deleteParcelTest() {
    UUID parcelId = UUID.randomUUID();

    // spotless:off
    given()
        .standaloneSetup(new ParcelResource(parcelService))
        .when()
        .delete("/api/v1/parcels/{parcelId}", parcelId)
        .then()
        .statusCode(204);
    // spotless:on

    verify(parcelService).deleteParcel(parcelId);
  }
}
