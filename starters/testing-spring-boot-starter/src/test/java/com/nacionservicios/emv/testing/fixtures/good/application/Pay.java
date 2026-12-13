package com.nacionservicios.emv.testing.fixtures.good.application;

import com.nacionservicios.emv.testing.fixtures.good.domain.Money;

public class Pay {
    public Money amount() {
        return new Money(1);
    }
}
