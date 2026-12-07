package lt.vgtu.konspektai.flashcards.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.account.service.AccountService;
import lt.vgtu.konspektai.catalog.service.CatalogService;
import lt.vgtu.konspektai.flashcards.domain.AdminFlashcardSetSummary;
import lt.vgtu.konspektai.flashcards.domain.FlashcardSet;
import lt.vgtu.konspektai.flashcards.domain.FlashcardSetSummary;
import lt.vgtu.konspektai.flashcards.domain.QuickCard;
import lt.vgtu.konspektai.flashcards.entity.FlashcardEntity;
import lt.vgtu.konspektai.flashcards.entity.FlashcardEntityMapper;
import lt.vgtu.konspektai.flashcards.entity.FlashcardSetEntity;
import lt.vgtu.konspektai.flashcards.repository.FlashcardRepository;
import lt.vgtu.konspektai.flashcards.repository.FlashcardSetRepository;
import lt.vgtu.konspektai.material.domain.MaterialForm;
import lt.vgtu.konspektai.material.domain.MaterialMetadata;
import lt.vgtu.konspektai.material.domain.MaterialStatus;
import lt.vgtu.konspektai.material.domain.MaterialSummary;
import lt.vgtu.konspektai.material.service.MaterialService;
import lt.vgtu.konspektai.shared.BusinessException;
import lt.vgtu.konspektai.shared.ForbiddenException;
import lt.vgtu.konspektai.shared.NotFoundException;
import lt.vgtu.konspektai.shared.UserPrincipal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Mokymosi kortelių rinkiniai (9FR). */
@Service
@Transactional
@RequiredArgsConstructor
public class FlashcardService {

    private final FlashcardSetRepository sets;
    private final FlashcardRepository cards;
    private final MaterialService materialService;
    private final CatalogService catalogService;
    private final FlashcardEntityMapper mapper;
    private final AccountService accountService;

    public UUID createSet(UUID userId, String title, UUID sourceNoteId) {
        UUID source = null;
        if (sourceNoteId != null) {
            source = materialService.find(sourceNoteId)
                    .filter(m -> m.form() == MaterialForm.NOTE && m.status() != MaterialStatus.REMOVED)
                    .map(MaterialSummary::id)
                    .orElseThrow(() -> new BusinessException("Konspektas nerastas."));
        }
        UUID id = materialService.createDraft(userId, MaterialForm.FLASHCARDS, title);
        FlashcardSetEntity set = new FlashcardSetEntity();
        set.setMaterialId(id);
        set.setSourceNoteId(source);
        sets.save(set);
        return id;
    }

    @Transactional(readOnly = true)
    public FlashcardSet forEditing(UUID setId, UUID userId) {
        MaterialSummary material = material(setId);
        if (!material.authorId().equals(userId)) {
            throw new ForbiddenException("Redaguoti rinkinį gali tik jo autorius.");
        }
        return view(material);
    }

    /** Kartojimui rinkinį gali atidaryti autorius arba bet kas, jei rinkinys paskelbtas. */
    @Transactional(readOnly = true)
    public FlashcardSet forStudy(UUID setId, UserPrincipal viewer) {
        MaterialSummary material = material(setId);
        if (!material.authorId().equals(viewer.id()) && !viewer.isAdmin() && material.status() != MaterialStatus.PUBLISHED) {
            throw new NotFoundException("Kortelių rinkinys nepasiekiamas.");
        }
        return view(material);
    }

    public void addCard(UUID setId, UUID userId, String question, String answer) {
        requireOwner(setId, userId);
        FlashcardEntity card = new FlashcardEntity();
        card.setSetId(setId);
        card.setQuestion(requireText(question));
        card.setAnswer(requireText(answer));
        card.setSortOrder((int) cards.countBySetId(setId) + 1);
        cards.save(card);
    }

    public void updateCard(UUID setId, UUID cardId, UUID userId, String question, String answer) {
        requireOwner(setId, userId);
        FlashcardEntity card = card(setId, cardId);
        card.setQuestion(requireText(question));
        card.setAnswer(requireText(answer));
    }

    public void deleteCard(UUID setId, UUID cardId, UUID userId) {
        requireOwner(setId, userId);
        cards.delete(card(setId, cardId));
    }

    public void publish(UUID setId, UUID userId, MaterialMetadata metadata) {
        requireOwner(setId, userId);
        if (cards.countBySetId(setId) == 0) {
            throw new BusinessException("Rinkiniui paskelbti reikia bent vienos kortelės.");
        }
        materialService.publish(setId, userId, metadata);
    }

    /** Kortelė iš pažymėto konspekto fragmento: į esamą arba naują rinkinį. Grąžina rinkinio id. */
    public UUID addQuickCard(UUID userId, QuickCard card) {
        UUID setId = card.setId();
        if (setId == null) {
            String title = card.newSetTitle() == null || card.newSetTitle().isBlank() ? "Kortelės" : card.newSetTitle();
            setId = createSet(userId, title, card.sourceNoteId());
        }
        addCard(setId, userId, card.question(), card.answer());
        return setId;
    }

    public void delete(UUID setId, UserPrincipal actor) {
        if (actor.isAdmin()) {
            material(setId);
            materialService.removeByAdmin(setId, actor);
            return;
        }
        requireOwner(setId, actor.id());
        materialService.delete(setId, actor.id());
    }

    /** Administratoriaus sąrašas: visų vartotojų rinkiniai (išskyrus pašalintus) su autorių vardais. */
    @Transactional(readOnly = true)
    public List<AdminFlashcardSetSummary> allSets() {
        List<FlashcardSetSummary> sets = materialService.summariesByForm(MaterialForm.FLASHCARDS).stream()
                .map(m -> new FlashcardSetSummary(m, cards.countBySetId(m.id())))
                .toList();
        Map<UUID, String> names = accountService.displayNames(sets.stream().map(s -> s.material().authorId()).toList());
        return sets.stream()
                .map(s -> new AdminFlashcardSetSummary(s, names.get(s.material().authorId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FlashcardSetSummary> mySets(UUID userId) {
        return materialService.summariesByAuthor(userId, MaterialForm.FLASHCARDS).stream()
                .filter(m -> m.status() != MaterialStatus.REMOVED)
                .map(m -> new FlashcardSetSummary(m, cards.countBySetId(m.id())))
                .toList();
    }

    private FlashcardSet view(MaterialSummary material) {
        FlashcardSetEntity set = sets.findById(material.id()).orElseThrow(() -> new NotFoundException("Rinkinys nerastas."));
        String sourceTitle = set.getSourceNoteId() == null ? null
                : materialService.find(set.getSourceNoteId()).map(MaterialSummary::title).orElse(null);
        return new FlashcardSet(material, mapper.toDomain(cards.findBySetIdOrderBySortOrderAsc(material.id())),
                set.getSourceNoteId(), sourceTitle, catalogService.topicPath(material.topicId()).orElse(null));
    }

    private MaterialSummary material(UUID setId) {
        return materialService.find(setId)
                .filter(m -> m.form() == MaterialForm.FLASHCARDS && m.status() != MaterialStatus.REMOVED)
                .orElseThrow(() -> new NotFoundException("Kortelių rinkinys nepasiekiamas."));
    }

    private void requireOwner(UUID setId, UUID userId) {
        if (!material(setId).authorId().equals(userId)) {
            throw new ForbiddenException("Keisti rinkinį gali tik jo autorius.");
        }
    }

    private FlashcardEntity card(UUID setId, UUID cardId) {
        return cards.findById(cardId)
                .filter(c -> c.getSetId().equals(setId))
                .orElseThrow(() -> new NotFoundException("Kortelė nerasta."));
    }

    private static String requireText(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("Kortelė turi turėti klausimą ir atsakymą.");
        }
        if (value.length() > 5000) {
            throw new BusinessException("Kortelės tekstas per ilgas.");
        }
        return value.trim();
    }

}
