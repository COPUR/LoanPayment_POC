package com.alico.loanpaymentservice.service;

import com.alico.loanpaymentservice.dto.CreateThresholdRequestDto;
import com.alico.loanpaymentservice.entity.LoanPaymentThreshold;
import com.alico.loanpaymentservice.repository.LoanPaymentThresholdRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class LoanPaymentThresholdService {

    @Autowired
    private LoanPaymentThresholdRepository repository;

    // 1) Create a new threshold
    public void createThreshold(CreateThresholdRequestDto req) {
        if (req.getThresholdKey() == null || req.getProductCode() == null) {
            throw new IllegalArgumentException("thresholdKey and productCode are required");
        }
        // Check if a row already exists
        boolean exists = repository.findByThresholdKeyAndProductCode(
                req.getThresholdKey(), req.getProductCode()).isPresent();
        if (exists) {
            throw new DuplicateKeyException("Threshold already exists for that key & product");
        }

        LoanPaymentThreshold entity = new LoanPaymentThreshold();
        entity.setThresholdKey(req.getThresholdKey());
        entity.setProduct_code(req.getProductCode());
        entity.setThresholdValue(req.getThresholdValue());
        entity.setTresholdVersion(req.getTresholdVersion() != null ? req.getTresholdVersion() : 1);
        entity.setDescription(req.getDescription());
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());
        repository.save(entity);
    }
    // 2)  Redis if cached, otherwise DB
    @Cacheable(value = "loanPaymentThresholds",
               key = "#thresholdKey + '_' + #productCode")
    public String getThresholdValue(String thresholdKey, String productCode) {
        Optional<LoanPaymentThreshold> opt =
            repository.findByThresholdKeyAndProductCode(thresholdKey, productCode);
        return opt.map(LoanPaymentThreshold::getThresholdValue).orElse(null);
    }

    // 3) Update the thresholdValue and version
    @CacheEvict(value = "loanPaymentThresholds",
                key = "#thresholdKey + '_' + #productCode")
    public void updateThresholdValue(String thresholdKey,
                                     String productCode,
                                     String newValue,
                                     Long newVersion) {
        Optional<LoanPaymentThreshold> opt =
            repository.findByThresholdKeyAndProductCode(thresholdKey, productCode);
        if (opt.isPresent()) {
            LoanPaymentThreshold threshold = opt.get();
            // for version logic:
            if (newVersion <= threshold.getTresholdVersion()) {
                throw new RuntimeException("Version conflict or invalid version");
            }
            threshold.setThresholdValue(newValue);
            threshold.setTresholdVersion(newVersion);
            threshold.setUpdatedAt(LocalDateTime.now());
            repository.save(threshold);
        } else {
            // Or create a new record if doesn't exist
            LoanPaymentThreshold newThreshold = new LoanPaymentThreshold();
            newThreshold.setThresholdKey(thresholdKey);
            newThreshold.setProduct_code(productCode);
            newThreshold.setThresholdValue(newValue);
            newThreshold.setTresholdVersion(newVersion == null ? 1 : newVersion);
            newThreshold.setCreatedAt(LocalDateTime.now());
            newThreshold.setUpdatedAt(LocalDateTime.now());
            repository.save(newThreshold);
        }
    }
}