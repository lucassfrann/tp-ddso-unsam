package ar.edu.unsam.ddso.tp.dto;

/** Body of POST /digitalizations/{id}/tags. The tag is chosen by id, from the existing set. */
public record DigitalizationTagRequestDTO(Long tagId) {}
