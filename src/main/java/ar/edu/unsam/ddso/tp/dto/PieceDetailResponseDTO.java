package ar.edu.unsam.ddso.tp.dto;

import java.time.LocalDate;
import java.util.List;

/** A piece with its digitalizations (each with its URL and tags), as seen by the API client. */
public record PieceDetailResponseDTO(
        Long id,
        String name,
        String description,
        LocalDate loadDate,
        List<DigitalizationResponseDTO> digitalizations) {}
