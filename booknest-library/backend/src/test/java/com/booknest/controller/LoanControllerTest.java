package com.booknest.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.booknest.exception.ApiException;
import com.booknest.exception.GlobalExceptionHandler;
import com.booknest.service.LoanService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(LoanController.class)
@Import(GlobalExceptionHandler.class)
class LoanControllerTest {
  @Autowired private MockMvc mockMvc;
  @MockBean private LoanService loanService;

  @Test
  void renewLoan_rejectsNonIntegerExtraDays() throws Exception {
    when(loanService.renewLoan(5L, null))
        .thenThrow(new ApiException(HttpStatus.BAD_REQUEST, "extraDays must be a whole number from 1 to 7"));

    for (String payload : new String[] {"{\"extraDays\":2.5}", "{\"extraDays\":\"3\"}", "{\"extraDays\":\"abc\"}", "{}"}) {
      mockMvc.perform(post("/api/loans/5/renew")
              .contentType(MediaType.APPLICATION_JSON)
              .content(payload))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.error").exists());
    }
  }

  @Test
  void returnLoan_rejectsNonStringCondition() throws Exception {
    mockMvc.perform(post("/api/loans/5/return")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"condition\":123}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }
}
