package cm.domeni.agriparcelle.api.error;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import cm.domeni.agriparcelle.api.ParcelResource;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelPayloadException;
import cm.domeni.agriparcelle.domain.exception.ParcelNotFoundException;
import cm.domeni.agriparcelle.domain.exception.ParcelOverlapException;
import cm.domeni.agriparcelle.service.ParcelService;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@ExtendWith(MockitoExtension.class)
class ApiExceptionHandlerTest {
  private static final String VALID_PAYLOAD =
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
      """;

  @Mock private ParcelService parcelService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    mockMvc =
        MockMvcBuilders.standaloneSetup(new ParcelResource(parcelService))
            .setControllerAdvice(new ApiExceptionHandler())
            .setValidator(validator)
            .build();
  }

  @Test
  void fetchParcelByIdWhenParcelDoesNotExistShouldReturnNotFoundPayload() throws Exception {
    UUID unknownParcelId = UUID.randomUUID();
    when(parcelService.getByParcelId(unknownParcelId)).thenThrow(new ParcelNotFoundException());

    mockMvc
        .perform(get("/api/v1/parcels/{parcelId}", unknownParcelId))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-404-001"))
        .andExpect(jsonPath("$.message").value("parcel not found"))
        .andExpect(jsonPath("$.path").value("/api/v1/parcels/" + unknownParcelId))
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andExpect(jsonPath("$.timestamp").exists());
  }

  @Test
  void createParcelWhenPayloadIsInvalidShouldReturnValidationPayload() throws Exception {
    mockMvc
        .perform(post("/api/v1/parcels").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-400-VALIDATION"))
        .andExpect(jsonPath("$.path").value("/api/v1/parcels"))
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andExpect(jsonPath("$.timestamp").exists());

    verifyNoInteractions(parcelService);
  }

  @Test
  void createParcelWhenServiceRejectsPayloadShouldReturnDomainPayload() throws Exception {
    when(parcelService.createParcel(any()))
        .thenThrow(new InvalidParcelPayloadException("create parcel payload is invalid"));

    mockMvc
        .perform(
            post("/api/v1/parcels").contentType(MediaType.APPLICATION_JSON).content(VALID_PAYLOAD))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-400-002"))
        .andExpect(jsonPath("$.message").value("create parcel payload is invalid"))
        .andExpect(jsonPath("$.path").value("/api/v1/parcels"))
        .andExpect(jsonPath("$.traceId").isNotEmpty())
        .andExpect(jsonPath("$.timestamp").exists());
  }

  @Test
  void createParcelWhenGeometryIsInvalidShouldReturnUnprocessableEntity() throws Exception {
    when(parcelService.createParcel(any()))
        .thenThrow(new InvalidParcelGeometryException("parcel boundary polygon is invalid"));

    mockMvc
        .perform(
            post("/api/v1/parcels").contentType(MediaType.APPLICATION_JSON).content(VALID_PAYLOAD))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-422-001"))
        .andExpect(jsonPath("$.message").value("parcel boundary polygon is invalid"))
        .andExpect(jsonPath("$.path").value("/api/v1/parcels"));
  }

  @Test
  void createParcelWhenOverlapOccursShouldReturnConflictWithConflictingId() throws Exception {
    UUID conflictId = UUID.randomUUID();
    when(parcelService.createParcel(any())).thenThrow(new ParcelOverlapException(conflictId));

    mockMvc
        .perform(
            post("/api/v1/parcels").contentType(MediaType.APPLICATION_JSON).content(VALID_PAYLOAD))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-409-001"))
        .andExpect(jsonPath("$.conflictingParcelId").value(conflictId.toString()))
        .andExpect(jsonPath("$.path").value("/api/v1/parcels"));
  }

  @Test
  void createParcelWhenJsonIsMalformedShouldReturnValidationPayload() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/parcels").contentType(MediaType.APPLICATION_JSON).content("{not-json"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-400-VALIDATION"))
        .andExpect(jsonPath("$.message").value("request payload is malformed"));

    verifyNoInteractions(parcelService);
  }

  @Test
  void unhandledExceptionShouldReturnInternalErrorPayload() throws Exception {
    UUID parcelId = UUID.randomUUID();
    when(parcelService.getByParcelId(parcelId))
        .thenThrow(new IllegalStateException("unexpected failure"));

    mockMvc
        .perform(get("/api/v1/parcels/{parcelId}", parcelId))
        .andExpect(status().isInternalServerError())
        .andExpect(jsonPath("$.code").value("AGRIPARCELLE-500-001"))
        .andExpect(jsonPath("$.message").value("internal server error"));
  }
}
