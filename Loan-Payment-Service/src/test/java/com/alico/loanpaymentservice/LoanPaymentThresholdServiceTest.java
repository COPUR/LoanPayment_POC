package com.alico.loanpaymentservice;

import com.alico.loanpaymentservice.dto.CreateThresholdRequestDto;
import com.alico.loanpaymentservice.entity.LoanPaymentThreshold;
import com.alico.loanpaymentservice.repository.LoanPaymentThresholdRepository;
import com.alico.loanpaymentservice.service.LoanPaymentThresholdService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanPaymentThresholdServiceTest {

    @Mock
    private LoanPaymentThresholdRepository repository;

    @InjectMocks
    private LoanPaymentThresholdService service;

    @Test
    void createThresholdValidatesRejectsDuplicatesAndPersists() {
        CreateThresholdRequestDto missing = new CreateThresholdRequestDto();
        assertThrows(IllegalArgumentException.class, () -> service.createThreshold(missing));

        CreateThresholdRequestDto req = new CreateThresholdRequestDto();
        req.setThresholdKey("MAX_LOANPAYMENT_TOTAL");
        req.setProductCode("DEFAULT_PRODUCT");
        req.setThresholdValue("50000");
        req.setDescription("Max total");

        when(repository.findByThresholdKeyAndProductCode("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT"))
                .thenReturn(Optional.of(new LoanPaymentThreshold()));
        assertThrows(DuplicateKeyException.class, () -> service.createThreshold(req));

        when(repository.findByThresholdKeyAndProductCode("MAX_LOANPAYMENT_TOTAL", "DEFAULT_PRODUCT"))
                .thenReturn(Optional.empty());
        service.createThreshold(req);

        ArgumentCaptor<LoanPaymentThreshold> captor = ArgumentCaptor.forClass(LoanPaymentThreshold.class);
        verify(repository).save(captor.capture());
        assertEquals("50000", captor.getValue().getThresholdValue());
        assertEquals(1L, captor.getValue().getTresholdVersion());
    }

    @Test
    void getAndUpdateThresholdValueCoversFoundMissingAndVersionConflict() {
        LoanPaymentThreshold existing = new LoanPaymentThreshold();
        existing.setThresholdKey("MAX_ONE_TIME_PAY");
        existing.setProductCode("DEFAULT_PRODUCT");
        existing.setThresholdValue("1000");
        existing.setTresholdVersion(2L);

        when(repository.findByThresholdKeyAndProductCode("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT"))
                .thenReturn(Optional.of(existing));

        assertEquals("1000", service.getThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT"));
        assertThrows(RuntimeException.class,
                () -> service.updateThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT", "2000", 2L));

        service.updateThresholdValue("MAX_ONE_TIME_PAY", "DEFAULT_PRODUCT", "2500", 3L);
        assertEquals("2500", existing.getThresholdValue());
        assertEquals(3L, existing.getTresholdVersion());
        verify(repository).save(existing);

        when(repository.findByThresholdKeyAndProductCode("NEW_KEY", "PROD_X")).thenReturn(Optional.empty());
        assertNull(service.getThresholdValue("NEW_KEY", "PROD_X"));

        service.updateThresholdValue("NEW_KEY", "PROD_X", "750", null);
        verify(repository, times(2)).save(any(LoanPaymentThreshold.class));
    }
}
