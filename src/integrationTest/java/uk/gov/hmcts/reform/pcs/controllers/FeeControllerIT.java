package uk.gov.hmcts.reform.pcs.controllers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;

import java.math.BigDecimal;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@PcsCcdEventTest
@DisplayName("Claim issue fee")
class FeeControllerIT extends AbstractPostgresContainerIT {

    private static final String PATH = "/fees/claim-issue";

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private FeeService feeService;

    @Test
    @DisplayName("Returns the fee the fees register holds for issuing a possession claim")
    void shouldReturnClaimIssueFeeFromFeesRegister() throws Exception {
        doReturn(FeeDetails.builder().code("FEE0412").version(4).feeAmount(new BigDecimal("404")).build())
            .when(feeService).getFee(FeeType.CASE_ISSUE_FEE);

        mockMvc.perform(MockMvcRequestBuilders.get(PATH).header("ServiceAuthorization", "Bearer service-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.amount").value("404.00"))
            .andExpect(jsonPath("$.code").value("FEE0412"))
            .andExpect(jsonPath("$.version").value(4));
    }

    @Test
    @DisplayName("Answers 503 when the fees register fails")
    void shouldReturn503WhenFeesRegisterFails() throws Exception {
        doThrow(new FeeNotFoundException("Unable to retrieve fee: CASE_ISSUE_FEE"))
            .when(feeService).getFee(FeeType.CASE_ISSUE_FEE);

        mockMvc.perform(MockMvcRequestBuilders.get(PATH).header("ServiceAuthorization", "Bearer service-token"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.message").value("The claim fee is unavailable"));
    }

    @Test
    @DisplayName("Rejects a request without a service token")
    void shouldRejectRequestWithoutServiceToken() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get(PATH)).andExpect(status().isBadRequest());
    }
}
