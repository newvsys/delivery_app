package com.delivery.grocery.model;

/** Unit of the pack size of a grocery product, e.g. 500 G, 1 L, 6 PIECE. */
public enum QuantityUnit {
    G("g"),
    KG("kg"),
    ML("ml"),
    L("L"),
    PIECE("pc"),
    PACK("pack");

    private final String label;

    QuantityUnit(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}

