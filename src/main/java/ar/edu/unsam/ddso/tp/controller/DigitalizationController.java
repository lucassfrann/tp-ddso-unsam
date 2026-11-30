package ar.edu.unsam.ddso.tp.controller;

import ar.edu.unsam.ddso.tp.dto.DigitalizationCreateRequestDTO;
import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.DigitalizationTagRequestDTO;
import ar.edu.unsam.ddso.tp.service.DigitalizationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DigitalizationController {

    private final DigitalizationService digitalizationService;

    public DigitalizationController(DigitalizationService digitalizationService) {
        this.digitalizationService = digitalizationService;
    }

    @PostMapping("/pieces/{pieceId}/digitalizations")
    public ResponseEntity<DigitalizationResponseDTO> create(
            @PathVariable("pieceId") Long pieceId,
            @RequestBody DigitalizationCreateRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(digitalizationService.create(pieceId, request));
    }

    // 200, not 201: nothing new is born here, an existing digitalization is updated.
    @PostMapping("/digitalizations/{id}/tags")
    public ResponseEntity<DigitalizationResponseDTO> tagWith(
            @PathVariable("id") Long id, @RequestBody DigitalizationTagRequestDTO request) {
        return ResponseEntity.ok(digitalizationService.tagWith(id, request));
    }

    // 200 with the updated digitalization, like tagWith, so the client sees the tag is gone.
    @DeleteMapping("/digitalizations/{id}/tags/{tagId}")
    public ResponseEntity<DigitalizationResponseDTO> untag(
            @PathVariable("id") Long id, @PathVariable("tagId") Long tagId) {
        return ResponseEntity.ok(digitalizationService.untag(id, tagId));
    }
}
