package com.example.dddecommerce.application.protection;

public interface TradeAdmission {

    Decision tryAdmit(Route route);

    enum Route { CHECKOUT, PAYMENT }

    enum Result { ALLOWED, LIMITED, UNAVAILABLE }

    record Decision(Result result, long retryAfterSeconds) {
    }
}
