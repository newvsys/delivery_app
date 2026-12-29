-- ============================================================
-- Last-mile delivery of grocery orders: store accepts / packs, a delivery person (rider) accepts the delivery
-- request, picks the order up and delivers it against a customer OTP.
-- ============================================================

ALTER TABLE grocery_orders ADD COLUMN delivery_person_id UUID;
ALTER TABLE grocery_orders ADD COLUMN delivery_otp VARCHAR(6);
ALTER TABLE grocery_orders ADD COLUMN delivery_otp_attempts INTEGER NOT NULL DEFAULT 0;
-- straight-line distance store -> customer, and the rider's fee for this order (set when a rider accepts)
ALTER TABLE grocery_orders ADD COLUMN delivery_distance_km NUMERIC(6, 2);
ALTER TABLE grocery_orders ADD COLUMN rider_payout NUMERIC(10, 2);
ALTER TABLE grocery_orders ADD COLUMN delivery_failure_reason VARCHAR(300);
ALTER TABLE grocery_orders ADD COLUMN accepted_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE grocery_orders ADD COLUMN packed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE grocery_orders ADD COLUMN assigned_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE grocery_orders ADD COLUMN picked_up_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE grocery_orders ADD COLUMN arrived_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE grocery_orders ADD COLUMN delivered_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE grocery_orders ADD CONSTRAINT fk_grocery_orders_delivery_person
    FOREIGN KEY (delivery_person_id) REFERENCES delivery_persons (id);

-- rider's active deliveries / history, and the open delivery requests
CREATE INDEX idx_grocery_orders_delivery_person ON grocery_orders (delivery_person_id, status);
CREATE INDEX idx_grocery_orders_dispatch ON grocery_orders (status, delivery_person_id);

