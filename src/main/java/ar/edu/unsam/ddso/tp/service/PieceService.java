package ar.edu.unsam.ddso.tp.service;

import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceCreateRequestDTO;
import ar.edu.unsam.ddso.tp.dto.PieceDetailResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceResponseDTO;
import ar.edu.unsam.ddso.tp.exception.ResourceNotFoundException;
import ar.edu.unsam.ddso.tp.model.Digitalization;
import ar.edu.unsam.ddso.tp.model.Piece;
import ar.edu.unsam.ddso.tp.model.Tag;
import ar.edu.unsam.ddso.tp.repository.PieceRepository;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PieceService {

    private final PieceRepository pieceRepository;

    public PieceService(PieceRepository pieceRepository) {
        this.pieceRepository = pieceRepository;
    }

    // ---------- Consultas ----------

    /**
     * A piece with its digitalizations (ordered by id) and their tags (by name, sorted). A missing
     * piece is a 404. The mapping happens inside the transaction because the digitalizations and
     * their tags are loaded lazily.
     */
    @Transactional(readOnly = true)
    public PieceDetailResponseDTO findById(Long id) {
        Piece piece =
                pieceRepository
                        .findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException("Piece not found: " + id));
        List<DigitalizationResponseDTO> digitalizations =
                piece.getDigitalizations().stream()
                        .sorted(
                                Comparator.comparing(
                                        Digitalization::getId,
                                        Comparator.nullsLast(Comparator.naturalOrder())))
                        .map(this::toDigitalizationResponse)
                        .toList();
        return new PieceDetailResponseDTO(
                piece.getId(),
                piece.getName(),
                piece.getDescription(),
                piece.getLoadDate(),
                digitalizations);
    }

    // ---------- Operaciones ----------

    @Transactional
    public PieceResponseDTO create(PieceCreateRequestDTO request) {
        Piece piece = Piece.create(request.name(), request.description());
        return toResponse(pieceRepository.save(piece));
    }

    // ---------- Privados ----------

    private PieceResponseDTO toResponse(Piece piece) {
        return new PieceResponseDTO(
                piece.getId(), piece.getName(), piece.getDescription(), piece.getLoadDate());
    }

    // Same mapping as DigitalizationService.toResponse. Kept here on purpose: it is a few lines and
    // a shared mapper class would be a new piece of structure for a single reuse.
    private DigitalizationResponseDTO toDigitalizationResponse(Digitalization digitalization) {
        List<String> tagNames =
                digitalization.getTags().stream().map(Tag::getName).sorted().toList();
        return new DigitalizationResponseDTO(
                digitalization.getId(),
                digitalization.getPiece().getId(),
                digitalization.getUrl(),
                digitalization.getDescription(),
                tagNames);
    }
}
