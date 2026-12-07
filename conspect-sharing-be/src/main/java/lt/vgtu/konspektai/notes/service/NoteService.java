package lt.vgtu.konspektai.notes.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.account.domain.UserSummary;
import lt.vgtu.konspektai.account.service.AccountService;
import lt.vgtu.konspektai.audit.service.AuditService;
import lt.vgtu.konspektai.catalog.service.CatalogService;
import lt.vgtu.konspektai.material.domain.MaterialForm;
import lt.vgtu.konspektai.material.domain.MaterialMetadata;
import lt.vgtu.konspektai.material.domain.MaterialStatus;
import lt.vgtu.konspektai.material.domain.MaterialSummary;
import lt.vgtu.konspektai.material.service.MaterialService;
import lt.vgtu.konspektai.notes.domain.ApplyResult;
import lt.vgtu.konspektai.notes.domain.CoAuthor;
import lt.vgtu.konspektai.notes.domain.CoAuthorStatus;
import lt.vgtu.konspektai.notes.domain.NoteAccess;
import lt.vgtu.konspektai.notes.domain.NoteAccessRevoked;
import lt.vgtu.konspektai.notes.domain.NoteEditor;
import lt.vgtu.konspektai.notes.domain.NoteSnapshot;
import lt.vgtu.konspektai.notes.domain.NoteSummary;
import lt.vgtu.konspektai.notes.domain.TextOp;
import lt.vgtu.konspektai.notes.entity.CoAuthorshipEntity;
import lt.vgtu.konspektai.notes.entity.NoteEntity;
import lt.vgtu.konspektai.notes.entity.NoteEntityMapper;
import lt.vgtu.konspektai.notes.repository.CoAuthorshipRepository;
import lt.vgtu.konspektai.notes.repository.NoteRepository;
import lt.vgtu.konspektai.notification.service.NotificationService;
import lt.vgtu.konspektai.shared.BusinessException;
import lt.vgtu.konspektai.shared.ForbiddenException;
import lt.vgtu.konspektai.shared.Markdown;
import lt.vgtu.konspektai.shared.NotFoundException;
import lt.vgtu.konspektai.shared.UserPrincipal;
import lt.vgtu.konspektai.shared.UiLinks;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Konspektų rengimas (7FR), bendraautorių valdymas ir bendras redagavimas (8FR).
 * Kiekvienas pakeitimas autorizuojamas serveryje (3NFR).
 */
@Service
@RequiredArgsConstructor
public class NoteService {

    public static final int MAX_CONTENT = 500_000;

    private final NoteRepository notes;
    private final CoAuthorshipRepository coauthors;
    private final NoteEntityMapper mapper;
    private final MaterialService materialService;
    private final AccountService accountService;
    private final CatalogService catalogService;
    private final Markdown markdown;
    private final NotificationService notificationService;
    private final AuditService auditService;
    private final CollabHub hub;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate transactionTemplate;
    private final UiLinks uiLinks;
    private final Clock clock;

    @Transactional
    public UUID create(UUID authorId, String title) {
        UUID id = materialService.createDraft(authorId, MaterialForm.NOTE, title);
        NoteEntity note = new NoteEntity();
        note.setMaterialId(id);
        note.setContent("");
        note.setRevision(0);
        note.setUpdatedAt(clock.instant());
        note.setUpdatedBy(authorId);
        notes.save(note);
        return id;
    }

    @Transactional(readOnly = true)
    public NoteAccess access(UUID noteId, UUID userId) {
        MaterialSummary material = materialService.find(noteId)
                .filter(m -> m.form() == MaterialForm.NOTE && m.status() != MaterialStatus.REMOVED)
                .orElse(null);
        if (material == null || userId == null) {
            return NoteAccess.NONE;
        }
        if (material.authorId().equals(userId)) {
            return NoteAccess.AUTHOR;
        }
        return coauthors.existsByNoteIdAndUserIdAndStatus(noteId, userId, CoAuthorStatus.ACTIVE) ? NoteAccess.COAUTHOR : NoteAccess.NONE;
    }

    @Transactional(readOnly = true)
    public NoteEditor editor(UUID noteId, UserPrincipal me) {
        NoteAccess access = access(noteId, me.id());
        // Administratorius mato bet kurį konspektą, bet tik skaito: redagavimo teisės (apply) jam nesuteikiamos.
        if (access == NoteAccess.NONE && !me.isAdmin()) {
            throw new ForbiddenException("Redaguoti konspektą gali tik autorius ir pakviesti bendraautoriai.");
        }
        MaterialSummary material = materialService.find(noteId).orElseThrow(() -> new NotFoundException("Konspektas nerastas."));
        NoteEntity note = notes.findById(noteId).orElseThrow(() -> new NotFoundException("Konspektas nerastas."));
        List<CoAuthor> rows = coauthors.findByNoteIdOrderByInvitedAtAsc(noteId).stream()
                .map(c -> {
                    UserSummary user = accountService.findById(c.getUserId()).orElse(null);
                    return new CoAuthor(c.getUserId(), user == null ? AccountService.DELETED_NAME : user.displayName(),
                            user == null ? "" : user.email(), c.getStatus() == CoAuthorStatus.ACTIVE);
                })
                .toList();
        return new NoteEditor(material, note.getContent(), note.getRevision(), access == NoteAccess.AUTHOR,
                access != NoteAccess.NONE, accountService.displayName(material.authorId()), rows, catalogService.topicPath(material.topicId()).orElse(null));
    }

    /** Konspekto peržiūra (saugus HTML iš Markdown). */
    @Transactional(readOnly = true)
    public String previewHtml(UUID noteId, UserPrincipal me) {
        if (me.isAdmin()) {
            // Administratorius mato bet kurį konspektą, bet tik skaito (redagavimo teisių neturi).
            NoteEntity note = notes.findById(noteId).orElseThrow(() -> new NotFoundException("Konspektas nerastas."));
            return markdown.toHtml(note.getContent());
        }
        return markdown.toHtml(editor(noteId, me).content());
    }

    /** Dabartinė konspekto būsena prisijungiančiam redaguotojui. */
    @Transactional(readOnly = true)
    public NoteSnapshot snapshot(UUID noteId) {
        return notes.findById(noteId).map(mapper::toSnapshot).orElseThrow(() -> new NotFoundException("Konspektas nerastas."));
    }

    /**
     * Pritaiko vartotojo pakeitimą. Vykdoma su konspekto užraktu: pakeitimas transformuojamas pagal
     * po {@code baseRevision} pritaikytus pakeitimus, išsaugomas, o {@code afterCommit} (pranešimų
     * išsiuntimas) vykdomas tame pačiame užrakte – taip visi dalyviai gauna pakeitimus ta pačia tvarka.
     */
    public void apply(UUID noteId, UUID userId, long baseRevision, TextOp op, Consumer<ApplyResult> afterCommit) {
        synchronized (hub.lock(noteId)) {
            ApplyResult result = transactionTemplate.execute(status -> {
                if (access(noteId, userId) == NoteAccess.NONE) {
                    throw new ForbiddenException("Neturite teisės redaguoti šio konspekto.");
                }
                NoteEntity note = notes.findById(noteId).orElseThrow(() -> new NotFoundException("Konspektas nerastas."));
                long current = note.getRevision();
                TextOp transformed = op;
                if (baseRevision > current) {
                    return ApplyResult.resync(current, note.getContent());
                }
                if (baseRevision < current) {
                    var since = hub.opsSince(noteId, baseRevision, current);
                    if (since.isEmpty()) {
                        return ApplyResult.resync(current, note.getContent());
                    }
                    for (TextOp applied : since.get()) {
                        transformed = transformed.transformAgainst(applied);
                    }
                }
                String content = transformed.applyTo(note.getContent());
                if (content.length() > MAX_CONTENT) {
                    throw new BusinessException("Konspektas per ilgas.");
                }
                long revision = current + 1;
                note.setContent(content);
                note.setRevision(revision);
                note.setUpdatedAt(clock.instant());
                note.setUpdatedBy(userId);
                hub.record(noteId, revision, transformed);
                return ApplyResult.applied(revision, content);
            });
            afterCommit.accept(result);
        }
    }

    @Transactional
    public void invite(UUID noteId, UserPrincipal actor, String email) {
        requireAuthor(noteId, actor.id(), "Kviesti bendraautorius gali tik konspekto autorius.");
        UserSummary invitee = accountService.findActiveByEmail(email)
                .orElseThrow(() -> new BusinessException("Aktyvus vartotojas su tokiu el. pašto adresu nerastas."));
        if (invitee.id().equals(actor.id())) {
            throw new BusinessException("Negalite pakviesti savęs.");
        }
        CoAuthorshipEntity coauthor = coauthors.findByNoteIdAndUserId(noteId, invitee.id()).orElseGet(() -> {
            CoAuthorshipEntity c = new CoAuthorshipEntity();
            c.setNoteId(noteId);
            c.setUserId(invitee.id());
            return c;
        });
        if (coauthor.getStatus() == CoAuthorStatus.ACTIVE) {
            throw new BusinessException("Šis vartotojas jau yra bendraautoris.");
        }
        coauthor.setStatus(CoAuthorStatus.ACTIVE);
        coauthor.setInvitedAt(clock.instant());
        coauthors.save(coauthor);

        MaterialSummary material = materialService.find(noteId).orElseThrow();
        String link = "/notes/" + noteId;
        notificationService.notify(invitee.id(),
                actor.displayName() + " pakvietė jus redaguoti konspektą „" + material.title() + "“.", link);
        notificationService.sendEmail(invitee.email(), "Kvietimas redaguoti konspektą",
                actor.displayName() + " pakvietė jus kartu redaguoti konspektą „" + material.title() + "“: " + uiLinks.to(link),
                uiLinks.to(link), "invite:" + coauthor.getId() + ":" + coauthor.getInvitedAt().toEpochMilli());
        auditService.record(actor, "COAUTHOR_INVITED", "NOTE", noteId, invitee.email());
    }

    @Transactional
    public void revoke(UUID noteId, UserPrincipal actor, UUID userId) {
        requireAuthor(noteId, actor.id(), "Atšaukti teises gali tik konspekto autorius.");
        CoAuthorshipEntity coauthor = coauthors.findByNoteIdAndUserId(noteId, userId)
                .orElseThrow(() -> new NotFoundException("Bendraautoris nerastas."));
        coauthor.setStatus(CoAuthorStatus.REVOKED);
        auditService.record(actor, "COAUTHOR_REVOKED", "NOTE", noteId, userId.toString());
        events.publishEvent(new NoteAccessRevoked(noteId, userId));
    }

    @Transactional
    public void publish(UUID noteId, UUID actorId, MaterialMetadata metadata) {
        requireAuthor(noteId, actorId, "Paskelbti konspektą gali tik jo autorius.");
        NoteEntity note = notes.findById(noteId).orElseThrow(() -> new NotFoundException("Konspektas nerastas."));
        if (note.getContent() == null || note.getContent().isBlank()) {
            throw new BusinessException("Tuščio konspekto paskelbti negalima.");
        }
        materialService.publish(noteId, actorId, metadata);
    }

    @Transactional
    public void delete(UUID noteId, UUID actorId) {
        requireAuthor(noteId, actorId, "Ištrinti konspektą gali tik jo autorius.");
        materialService.delete(noteId, actorId);
    }

    @Transactional(readOnly = true)
    public List<NoteSummary> myNotes(UUID userId) {
        List<NoteSummary> rows = new ArrayList<>();
        materialService.summariesByAuthor(userId, MaterialForm.NOTE).forEach(m -> rows.add(new NoteSummary(m, true, null)));
        List<UUID> shared = coauthors.findByUserIdAndStatus(userId, CoAuthorStatus.ACTIVE).stream()
                .map(CoAuthorshipEntity::getNoteId).toList();
        List<MaterialSummary> sharedMaterials = materialService.findAll(shared).stream()
                .filter(m -> m.status() != MaterialStatus.REMOVED).toList();
        Map<UUID, String> authors = accountService.displayNames(sharedMaterials.stream().map(MaterialSummary::authorId).toList());
        sharedMaterials.forEach(m -> rows.add(new NoteSummary(m, false, authors.get(m.authorId()))));
        rows.sort(Comparator.comparing((NoteSummary r) -> r.material().updatedAt()).reversed());
        return rows;
    }

    private void requireAuthor(UUID noteId, UUID userId, String message) {
        if (access(noteId, userId) != NoteAccess.AUTHOR) {
            throw new ForbiddenException(message);
        }
    }

}
