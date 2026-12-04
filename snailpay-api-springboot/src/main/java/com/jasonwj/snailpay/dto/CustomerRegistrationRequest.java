package com.jasonwj.snailpay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class CustomerRegistrationRequest {
    private String email;
    private String phone;
    private String firstName;
    private String middleName;
    private String lastName;
    private String suffix;
    private LocalDate dateOfBirth;

    @NotBlank
    @Size(min = 12, max = 128)   // max stops a huge payload from burning Argon2 memory/CPU
    String password;

    @Override
    public String toString() {
        return "CustomerRegistrationRequest[email=" + email + ", password=******]";
    }
}