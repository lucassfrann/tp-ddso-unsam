package ar.edu.unsam.ddso.tp.service;

import ar.edu.unsam.ddso.tp.dto.DigitalizationCreateRequestDTO;
import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.DigitalizationTagRequestDTO;
import ar.edu.unsam.ddso.tp.exception.InvalidRequestException;
import ar.edu.unsam.ddso.tp.exception.ResourceNotFoundException;
import ar.edu.unsam.ddso.tp.model.Digitalization;
import ar.edu.unsam.ddso.tp.model.Piece;
import ar.edu.unsam.ddso.tp.model.Tag;
import ar.edu.unsam.ddso.tp.repository.DigitalizationRepository;
import ar.edu.unsam.ddso.tp.repository.PieceRepository;
import ar.edu.unsam.ddso.tp.repository.TagRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DigitalizationService {

    private final PieceRepository pieceRepository;
    private final DigitalizationRepository digitalizationRepository;
    private final TagRepository tagRepository;

    public DigitalizationService(
            PieceRepository pieceRepository,
            DigitalizationRepository digitalizationRepository,
            TagRepository tagRepository) {
        this.pieceRepository = pieceRepository;
        this.digitalizationRepository = digitalizationRepository;
        this.tagRepository = tagRepository;
    }

    // ---------- Operaciones ----------

    /**
     * Associates a new digitalization to an existing piece. A missing piece is a 404; the URL and
     * description rules are enforced by the domain.
     */
    @Transactional
    public DigitalizationResponseDTO create(Long pieceId, DigitalizationCreateRequestDTO request) {
        Piece piece =
                pieceRepository
                        .findById(pieceId)
                        .orElseThrow(
                                () -> new ResourceNotFoundException("Piece not found: " + pieceId));
        Digitalization digitalization =
                piece.addDigitalization(request.url(), request.description());
        return toResponse(digitalizationRepository.save(digitalization));
    }

    /**
     * Catalogs a digitalization with an existing tag. A missing digitalization or tag is a 404; a
     * request without tag id is a 400. Whether the tag is already there is decided by the entity.
     */
    @Transactional
    public DigitalizationResponseDTO tagWith(
            Long digitalizationId, DigitalizationTagRequestDTO request) {
        Digitalization digitalization =
                digitalizationRepository
                        .findById(digitalizationId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Digitalization not found: " + digitalizationId));
        Tag tag = findTag(request.tagId());
        digitalization.tagWith(tag);
        return toResponse(digitalizationRepository.save(digitalization));
    }

    /**
     * Removes a tag from a digitalization. A missing digitalization or tag is a 404. Removing a tag
     * the digitalization does not have changes nothing: the entity decides.
     */
    @Transactional
    public DigitalizationResponseDTO untag(Long digitalizationId, Long tagId) {
        Digitalization digitalization =
                digitalizationRepository
                        .findById(digitalizationId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Digitalization not found: " + digitalizationId));
        Tag tag = findTag(tagId);
        digitalization.untag(tag);
        return toResponse(digitalizationRepository.save(digitalization));
    }

    // ---------- Privados ----------

    private Tag findTag(Long tagId) {
        // findById(null) ends in a 500 (NullPointerException or InvalidDataAccessApiUsageException,
        // depending on the profile), so a missing tag id is rejected before asking the repository.
        // It is an incomplete request, not a tag that does not exist: 400, not 404.
        if (tagId == null) {
            throw new InvalidRequestException("tagId is required");
        }
        return tagRepository
                .findById(tagId)
                .orElseThrow(() -> new ResourceNotFoundException("Tag not found: " + tagId));
    }

    private DigitalizationResponseDTO toResponse(Digitalization digitalization) {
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
