package com.jasonwj.snailpay.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
public class CustomerRegistrationRequest {

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @NotBlank
    @Pattern(
            regexp = "^\\+?[1-9][0-9]{6,14}$",
            message = "Enter a valid phone number in international format"
    )
    private String phone;

    @NotBlank
    @Size(min = 2, max = 255)
    private String firstName;

    @Size(max = 255)
    private String middleName;

    @NotBlank
    @Size(min = 2, max = 255)
    private String lastName;

    @NotBlank
    @Size(min = 2, max = 255)
    private String secondLastName;

    @Size(max = 20)
    @Pattern(regexp = "^[a-zA-Z. -]*$")
    private String suffix;

    @NotNull
    @Past
    private LocalDate dateOfBirth;

    @NotBlank
    @Size(min = 12, max = 128)
    private String password;
}