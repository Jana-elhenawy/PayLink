package com.paylink.biller.callback.controller;

import com.paylink.biller.callback.service.TopUpNetCallbackService;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.CallbackHandlingResult;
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
public class BillerCallbackController {

  private final TopUpNetCallbackService callbackService;
  private final BillerIntegrationProperties properties;

  public BillerCallbackController(
      TopUpNetCallbackService callbackService, BillerIntegrationProperties properties) {
    this.callbackService = callbackService;
    this.properties = properties;
  }

  @PostMapping(value = "/topupnet", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<CallbackResponse> topUpNet(
      @RequestBody byte[] rawPayload, HttpServletRequest request) {
    String signature = request.getHeader(properties.getTopupnet().getSignatureHeader());
    CallbackHandlingResult result = callbackService.handle(signature, rawPayload);
    return ResponseEntity.ok(new CallbackResponse(result));
  }

  public record CallbackResponse(CallbackHandlingResult status) {}
}
