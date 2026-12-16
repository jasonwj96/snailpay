package com.jasonwj.snailpay.models;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("payment_methods")
@Getter
@Setter
@NoArgsConstructor
public class PaymentMethod {

    @Id
    private UUID id;

    @Column("customer_id")
    private UUID customerId;

    private String brand;

    private String last4;

    @Column("exp_month")
    private int expMonth;

    @Column("exp_year")
    private int expYear;

    @Column("processor_token")
    private String processorToken;

    private String status = "ACTIVE";

    // Named "defaultMethod", not "isDefault": same reason as CustomerAddress.current.
    @Column("is_default")
    private boolean defaultMethod;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;

    @LastModifiedDate
    @Column("updated_at")
    private Instant updatedAt;
}
