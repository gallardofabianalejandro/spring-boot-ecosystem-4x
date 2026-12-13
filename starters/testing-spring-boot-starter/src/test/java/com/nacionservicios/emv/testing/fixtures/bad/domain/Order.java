package com.nacionservicios.emv.testing.fixtures.bad.domain;

import com.nacionservicios.emv.testing.fixtures.bad.application.Pay;

public class Order {
    public Pay pay() {
        return new Pay();
    }
}
