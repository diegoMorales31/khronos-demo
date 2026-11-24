package com.moga.khronosdemo.dtos.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UserUpdateRequestDTO(
        @NotBlank @Size(min = 3, max = 50)
        String username,

        @NotBlank @Size(max = 50)
        String firstName,

        @NotBlank @Size(max = 100)
        String lastName,

        @Pattern(regexp = "^\\+?[0-9 ]{6,20}$", message = "{khronos.validation.phone}")
        String phoneNumber,

        // Optional: a blank one is saved as none
        @Email @Size(max = 255)
        String email
) {
}
