package com.moga.khronosdemo.dtos.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;

// An event in every zone of the establishment: the same fields as EventRequestDTO, without a zone
public record GlobalEventRequestDTO(

        @NotBlank @Size(max = 100)
        String title,

        @NotNull
        LocalDateTime dateTime,

        @NotNull @Positive
        Integer peopleNumber,

        @Size(max = 500)
        String description
) {
}
