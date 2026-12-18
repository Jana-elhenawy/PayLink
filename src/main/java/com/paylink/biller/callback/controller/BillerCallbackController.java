package com.paylink.biller.callback.controller;

import com.paylink.biller.callback.service.TopUpNetCallbackService;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.CallbackHandlingResult;
import com.paylink.common.exception.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Provider callback endpoints. These are authenticated by provider signatures, not user roles. */
@RestController
@Profile("billers")
@RequestMapping("/api/v1/billers/callbacks")
@SecurityRequirements
@Tag(
    name = "Provider Callbacks",
    description =
        "Provider-to-PayLink callback endpoints, enabled only with the billers Spring profile. Provider signature authentication is handled by callback processing; no caller-role requirement is declared here.")
public class BillerCallbackController {

  private final TopUpNetCallbackService callbackService;
  private final BillerIntegrationProperties properties;

  public BillerCallbackController(
      TopUpNetCallbackService callbackService, BillerIntegrationProperties properties) {
    this.callbackService = callbackService;
    this.properties = properties;
  }

  @Operation(
      summary = "Receive TopUpNet callback",
      description =
          "Accepts the raw JSON callback payload. The provider signature is read from the configured signature header. Available only with the billers Spring profile.")
  @Parameters({
    @Parameter(
        name = "X-TopUpNet-Signature",
        in = ParameterIn.HEADER,
        description =
            "Provider HMAC-SHA256 signature (header name configurable via paylink.billers.topupnet.signature-header; defaults to X-TopUpNet-Signature)",
        required = true)
  })
  @ApiResponses({
    @ApiResponse(
        responseCode = "200",
        description = "Callback processed",
        content = @Content(schema = @Schema(implementation = CallbackResponse.class))),
    @ApiResponse(
        responseCode = "400",
        description = "Callback payload invalid",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class))),
    @ApiResponse(
        responseCode = "401",
        description = "Provider signature invalid",
        content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
  })
  @PostMapping(value = "/topupnet", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<CallbackResponse> topUpNet(
      @Parameter(
              description = "Raw provider callback JSON bytes",
              required = true,
              content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE))
          @RequestBody
          byte[] rawPayload,
      @Parameter(hidden = true) HttpServletRequest request) {
    String signature = request.getHeader(properties.getTopupnet().getSignatureHeader());
    CallbackHandlingResult result = callbackService.handle(signature, rawPayload);
    return ResponseEntity.ok(new CallbackResponse(result));
  }

  public record CallbackResponse(CallbackHandlingResult status) {}
}
