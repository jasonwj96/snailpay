package com.jasonwj.snailpay.models;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Table("merchants")
@Getter
@Setter
@NoArgsConstructor
public class Merchant {

    @Id
    private UUID id;

    private String name;

    @Column("api_key_hash")
    private String apiKeyHash;

    @Column("redirect_origin")
    private String redirectOrigin;

    private String status;

    @CreatedDate
    @Column("created_at")
    private Instant createdAt;
}
