package com.alico.loanservice.events;

import com.alico.loanservice.entity.LoanAgreement;
import org.springframework.context.ApplicationEvent;

public class LoanEvent extends ApplicationEvent {
    private final LoanAgreement loanAgreement;
    private final String changeType;

    public LoanEvent(Object source, LoanAgreement loanAgreement, String changeType) {
        super(source);
        this.loanAgreement = loanAgreement;
        this.changeType = changeType;
    }

    public LoanAgreement getLoanAgreement() {
        return loanAgreement;
    }

    public String getChangeType() {
        return changeType;
    }
}