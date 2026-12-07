package lt.vgtu.konspektai.flashcards.dto;

import java.util.List;

import lt.vgtu.konspektai.flashcards.domain.AdminFlashcardSetSummary;
import lt.vgtu.konspektai.flashcards.domain.FlashcardSet;
import lt.vgtu.konspektai.flashcards.domain.FlashcardSetSummary;
import lt.vgtu.konspektai.flashcards.domain.QuickCard;
import lt.vgtu.konspektai.material.domain.MaterialMetadata;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/** API užklausos → domeno modeliai ir domeno modeliai → API atsakymai. */
@Mapper
public interface FlashcardDtoMapper {

    MaterialMetadata toMetadata(PublishRequest request);

    QuickCard toDomain(QuickCardRequest request);

    @Mapping(target = "id", source = "material.id")
    @Mapping(target = "title", source = "material.title")
    @Mapping(target = "status", source = "material.status")
    @Mapping(target = "statusLabel", source = "material.status.label")
    SetRowResponse toResponse(FlashcardSetSummary set);

    List<SetRowResponse> toResponses(List<FlashcardSetSummary> sets);

    @Mapping(target = "id", source = "set.material.id")
    @Mapping(target = "title", source = "set.material.title")
    @Mapping(target = "status", source = "set.material.status")
    @Mapping(target = "statusLabel", source = "set.material.status.label")
    @Mapping(target = "cardCount", source = "set.cardCount")
    @Mapping(target = "authorName", source = "authorName")
    AdminSetRowResponse toAdminResponse(AdminFlashcardSetSummary row);

    List<AdminSetRowResponse> toAdminResponses(List<AdminFlashcardSetSummary> rows);

    @Mapping(target = "set", source = "set")
    @Mapping(target = "statusLabel", source = "material.status.label")
    SetResponse toResponse(FlashcardSet set);

    SetBodyResponse toBody(FlashcardSet set);
}
