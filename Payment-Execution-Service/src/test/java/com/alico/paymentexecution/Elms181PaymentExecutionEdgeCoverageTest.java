package com.alico.paymentexecution;

import com.alico.paymentexecution.outbox.PaymentExecutionOutboxRelay;
import com.alico.paymentexecution.repository.OutboxEventRepository;
import com.alico.paymentexecution.service.PaymentControlRecordService;
import com.alico.paymentexecution.dto.PaymentExecutionDtos.RepaymentExecutionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Elms181PaymentExecutionEdgeCoverageTest extends AbstractPostgresTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PaymentControlRecordService controlRecordService;

    @Autowired
    private OutboxEventRepository outboxRepo;

    @Test
    @SuppressWarnings("unchecked")
    void coversMissingAuditNotFoundIdempotentAuditAndRelayFailureRelease() throws Exception {
        mockMvc.perform(get("/api/v1/payment-executions/NO-SUCH-AUDIT/compensation-audit"))
                .andExpect(status().isNotFound());

        controlRecordService.initiate(new RepaymentExecutionRequest(
                "EDGE-REV-1", "L-E", "A-E", "ACC-E", new BigDecimal("75.00"), "USD"));
        controlRecordService.markReversed("EDGE-REV-1", "");
        // Second reversal call hits idempotent compensation audit guard cleanly
        controlRecordService.markReversed("EDGE-REV-1", "duplicate");
        assertThat(controlRecordService.getCompensationAudit("EDGE-REV-1").reversalReference())
                .isEqualTo("EDGE-REV-1-REV");

        KafkaTemplate<String, String> failingKafka = mock(KafkaTemplate.class);
        when(failingKafka.send(anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("broker outage"));
        PaymentExecutionOutboxRelay relay = new PaymentExecutionOutboxRelay(
                outboxRepo, failingKafka, "skip-locked", 10, "payment-execution-events");
        assertThatThrownBy(relay::publishOutboxEvents).isInstanceOf(IllegalStateException.class);
        // Claims were released so rows remain pending
        assertThat(outboxRepo.findPendingBatchForUpdateSkipLocked(10)).isNotEmpty();
    }
}
