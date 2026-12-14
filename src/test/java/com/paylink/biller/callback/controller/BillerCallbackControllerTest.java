package com.paylink.biller.callback.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paylink.biller.callback.service.TopUpNetCallbackService;
import com.paylink.biller.config.BillerIntegrationProperties;
import com.paylink.biller.contract.CallbackHandlingResult;
import com.paylink.biller.exception.CallbackException;
import com.paylink.biller.support.BillerTestFixtures;
import com.paylink.common.exception.GlobalExceptionHandler;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class BillerCallbackControllerTest {

  @Mock private TopUpNetCallbackService callbackService;

  private MockMvc mockMvc;
  private String signatureHeader;

  @BeforeEach
  void setUp() {
    BillerIntegrationProperties properties = BillerTestFixtures.properties();
    signatureHeader = properties.getTopupnet().getSignatureHeader();
    mockMvc =
        MockMvcBuilders.standaloneSetup(new BillerCallbackController(callbackService, properties))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  @Test
  void passesRawPayloadAndSignatureToService() throws Exception {
    byte[] payload =
        "{\"paymentReference\":\"PAY-1\",\"status\":\"SUCCESS\"}".getBytes(StandardCharsets.UTF_8);
    when(callbackService.handle(eq("signed"), any(byte[].class)))
        .thenReturn(CallbackHandlingResult.DUPLICATE);

    mockMvc
        .perform(
            post("/api/v1/billers/callbacks/topupnet")
                .contentType(MediaType.APPLICATION_JSON)
                .header(signatureHeader, "signed")
                .content(payload))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("DUPLICATE"));

    ArgumentCaptor<byte[]> captor = ArgumentCaptor.forClass(byte[].class);
    org.mockito.Mockito.verify(callbackService).handle(eq("signed"), captor.capture());
    assertArrayEquals(payload, captor.getValue());
  }

  @Test
  void unauthenticatedCallbackReturns401() throws Exception {
    when(callbackService.handle(any(), any(byte[].class)))
        .thenThrow(CallbackException.unauthenticated());

    mockMvc
        .perform(
            post("/api/v1/billers/callbacks/topupnet")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("CALLBACK_UNAUTHENTICATED"));
  }
}
