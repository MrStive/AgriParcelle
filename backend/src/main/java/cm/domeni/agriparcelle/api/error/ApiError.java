package cm.domeni.agriparcelle.api.error;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record ApiError(
    String code,
    String message,
    Instant timestamp,
    String path,
    String traceId,
    @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable UUID conflictingParcelId) {

  public ApiError(String code, String message, Instant timestamp, String path, String traceId) {
    this(code, message, timestamp, path, traceId, null);
  }
}
