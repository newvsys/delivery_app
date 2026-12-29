package com.delivery.auth.service;

/** Details needed to create a new account. */
public record NewAccount(String fullName, String email, String phone, String password) {

    /** Never leak the password into logs. */
    @Override
    public String toString() {
        return "NewAccount[fullName=" + fullName + ", email=" + email + ", phone=" + phone + ", password=***]";
    }
}

