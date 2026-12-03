package com.alico.loanservice.entity;


import javax.money.CurrencyUnit;
import javax.money.Monetary;
import java.util.Set;
import java.util.stream.Collectors;

public enum LoanCurrency {
    USD, EUR, GBP, JPY, AUD, CAD, CHF, CNY, SEK, NZD, TRY;

    public static Set<String> getAllCurrencyCodes() {
        return Monetary.getCurrencies().stream()
                .map(CurrencyUnit::getCurrencyCode)
                .collect(Collectors.toSet());
    }
}