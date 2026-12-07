package lt.vgtu.konspektai.material.service;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.account.service.AccountService;
import lt.vgtu.konspektai.audit.service.AuditService;
import lt.vgtu.konspektai.catalog.domain.TopicPath;
import lt.vgtu.konspektai.catalog.service.CatalogService;
import lt.vgtu.konspektai.material.domain.CommentStatus;
import lt.vgtu.konspektai.material.domain.CommentSummary;
import lt.vgtu.konspektai.material.domain.CommentView;
import lt.vgtu.konspektai.material.domain.ContentView;
import lt.vgtu.konspektai.material.domain.FileDownload;
import lt.vgtu.konspektai.material.domain.Material;
import lt.vgtu.konspektai.material.domain.MaterialDetails;
import lt.vgtu.konspektai.material.domain.MaterialForm;
import lt.vgtu.konspektai.material.domain.MaterialMetadata;
import lt.vgtu.konspektai.material.domain.MaterialStatus;
import lt.vgtu.konspektai.material.domain.MaterialSummary;
import lt.vgtu.konspektai.material.domain.ScanStatus;
import lt.vgtu.konspektai.material.domain.SearchCriteria;
import lt.vgtu.konspektai.material.domain.SearchHit;
import lt.vgtu.konspektai.material.domain.SearchPage;
import lt.vgtu.konspektai.material.domain.UploadOutcome;
import lt.vgtu.konspektai.material.entity.CommentEntity;
import lt.vgtu.konspektai.material.entity.MaterialEntity;
import lt.vgtu.konspektai.material.entity.MaterialEntityMapper;
import lt.vgtu.konspektai.material.entity.RatingEntity;
import lt.vgtu.konspektai.material.entity.StoredFileEntity;
import lt.vgtu.konspektai.material.repository.CommentRepository;
import lt.vgtu.konspektai.material.repository.MaterialRepository;
import lt.vgtu.konspektai.material.repository.RatingRepository;
import lt.vgtu.konspektai.material.repository.StoredFileRepository;
import lt.vgtu.konspektai.shared.BusinessException;
import lt.vgtu.konspektai.shared.ForbiddenException;
import lt.vgtu.konspektai.shared.NotFoundException;
import lt.vgtu.konspektai.shared.UserPrincipal;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Medžiagos įkėlimas, paskelbimas, paieška, peržiūra, vertinimas ir komentavimas (2FR–6FR).
 */
@lombok.extern.slf4j.Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class MaterialService {

    public static final long MAX_FILE_SIZE = 50L * 1024 * 1024;
    public static final int PAGE_SIZE = 20;
    private static final UUID NONE = new UUID(0, 0);

    static final Map<String, String> ALLOWED_TYPES = Map.of(
            "pdf", "application/pdf",
            "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "txt", "text/plain",
            "png", "image/png",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg");

    private final MaterialRepository materials;
    private final StoredFileRepository files;
    private final RatingRepository ratings;
    private final CommentRepository comments;
    private final MaterialEntityMapper mapper;
    private final FileStorage storage;
    private final VirusScanner scanner;
    private final CatalogService catalogService;
    private final AccountService accountService;
    private final AuditService auditService;
    private final List<MaterialContentProvider> contentProviders;
    private final Clock clock;

    // ---------- Įkėlimas ir paskelbimas ----------

    /** Failo įkėlimas pagal paskelbimo sprendimų medį (7.9 pav.). */
    public UploadOutcome upload(UUID authorId, MaterialMetadata metadata, MultipartFile file) {
        validateMetadata(metadata);
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Pasirinkite failą.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new BusinessException("Failas per didelis – leidžiama daugiausia 50 MB.");
        }
        String extension = extension(file.getOriginalFilename());
        String mimeType = ALLOWED_TYPES.get(extension);
        if (mimeType == null) {
            throw new BusinessException("Neleidžiamas failo formatas. Leidžiami: PDF, DOCX, PPTX, TXT, PNG, JPG.");
        }

        String key;
        try {
            key = storage.saveToQuarantine(file.getInputStream());
        } catch (IOException e) {
            // Serverio operacinės sistemos antivirusinė programa gali užblokuoti laikinąjį failą dar prieš patikrą.
            if (String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT).contains("virus")) {
                throw new BusinessException("Failas neperėjo antivirusinės patikros ir buvo atmestas.");
            }
            log.warn("Nepavyko nuskaityti įkeliamo failo: {}", e.getMessage());
            throw new BusinessException("Nepavyko nuskaityti failo – bandykite įkelti dar kartą.");
        }
        ScanStatus scan = scanner.scan(storage.quarantined(key));
        if (scan == ScanStatus.INFECTED) {
            storage.deleteQuietly(key);
            throw new BusinessException("Failas neperėjo antivirusinės patikros ir buvo atmestas.");
        }

        Instant now = clock.instant();
        MaterialEntity material = new MaterialEntity();
        material.setAuthorId(authorId);
        material.setForm(MaterialForm.FILE);
        applyMetadata(material, metadata);
        material.setCreatedAt(now);
        material.setUpdatedAt(now);

        StoredFileEntity stored = new StoredFileEntity();
        stored.setMaterialId(material.getId());
        stored.setStorageKey(key);
        stored.setOriginalName(cleanFileName(file.getOriginalFilename()));
        stored.setMimeType(mimeType);
        stored.setSizeBytes(file.getSize());
        stored.setScanStatus(scan);

        boolean pending = scan == ScanStatus.UNAVAILABLE;
        if (pending) {
            material.setStatus(MaterialStatus.DRAFT);
        } else {
            storage.promote(key);
            material.setStatus(MaterialStatus.PUBLISHED);
            material.setPublishedAt(now);
            material.setVersion(1);
        }
        materials.save(material);
        files.save(stored);
        return new UploadOutcome(material.getId(), pending);
    }

    public UUID createDraft(UUID authorId, MaterialForm form, String title) {
        Instant now = clock.instant();
        MaterialEntity material = new MaterialEntity();
        material.setAuthorId(authorId);
        material.setForm(form);
        material.setTitle(requireTitle(title));
        material.setStatus(MaterialStatus.DRAFT);
        material.setCreatedAt(now);
        material.setUpdatedAt(now);
        return materials.save(material).getId();
    }

    public void publish(UUID materialId, UUID actorId, MaterialMetadata metadata) {
        MaterialEntity material = load(materialId);
        requireAuthor(material, actorId, "Paskelbti gali tik medžiagos autorius.");
        if (material.getStatus() == MaterialStatus.REMOVED) {
            throw new BusinessException("Pašalintos medžiagos paskelbti negalima.");
        }
        validateMetadata(metadata);
        applyMetadata(material, metadata);
        Instant now = clock.instant();
        if (material.getStatus() != MaterialStatus.PUBLISHED) {
            material.setStatus(MaterialStatus.PUBLISHED);
            material.setPublishedAt(now);
        }
        material.setVersion(material.getVersion() + 1);
        material.setUpdatedAt(now);
    }

    public void rename(UUID materialId, UUID actorId, String title) {
        MaterialEntity material = load(materialId);
        requireAuthor(material, actorId, "Keisti gali tik autorius.");
        material.setTitle(requireTitle(title));
        material.setUpdatedAt(clock.instant());
    }

    /** Savo failo medžiagos metaduomenų redagavimas (U11). */
    public void updateMetadata(UUID materialId, UUID actorId, MaterialMetadata metadata) {
        MaterialEntity material = load(materialId);
        requireAuthor(material, actorId, "Redaguoti gali tik autorius.");
        if (material.getStatus() == MaterialStatus.REMOVED) {
            throw new NotFoundException("Medžiaga nebepasiekiama.");
        }
        validateMetadata(metadata);
        applyMetadata(material, metadata);
        material.setVersion(material.getVersion() + 1);
        material.setUpdatedAt(clock.instant());
    }

    /** Autorius pašalina savo medžiagą (U12): vieša prieiga ir failas panaikinami. */
    public void delete(UUID materialId, UUID actorId) {
        MaterialEntity material = load(materialId);
        requireAuthor(material, actorId, "Pašalinti gali tik autorius.");
        markRemoved(material);
    }

    public void removeByModeration(UUID materialId) {
        markRemoved(load(materialId));
    }

    /** Administratorius pašalina medžiagą (ADM-3, ADM-4); veiksmas registruojamas audito žurnale. */
    public void removeByAdmin(UUID materialId, UserPrincipal admin) {
        if (load(materialId).getStatus() == MaterialStatus.REMOVED) {
            throw new NotFoundException("Medžiaga nebepasiekiama.");
        }
        removeByModeration(materialId);
        auditService.record(admin, "MATERIAL_REMOVED_BY_ADMIN", "MATERIAL", materialId, null);
    }

    private void markRemoved(MaterialEntity material) {
        material.setStatus(MaterialStatus.REMOVED);
        material.setUpdatedAt(clock.instant());
        files.findByMaterialId(material.getId()).ifPresent(f -> storage.deleteQuietly(f.getStorageKey()));
    }

    // ---------- Paieška ir peržiūra ----------

    @Transactional(readOnly = true)
    public SearchPage search(SearchCriteria criteria) {
        String q = "%" + (criteria.query() == null ? "" : criteria.query().trim().toLowerCase(Locale.ROOT)) + "%";
        Optional<List<UUID>> topicIds = catalogService.topicIdsUnder(
                criteria.universityId(), criteria.programId(), criteria.subjectId(), criteria.topicId());
        boolean anyTopic = topicIds.isEmpty();
        List<UUID> topics = topicIds.filter(l -> !l.isEmpty()).orElse(List.of(NONE));
        boolean anyType = criteria.typeId() == null;
        Sort sort = "rating".equals(criteria.sort())
                ? Sort.by(Sort.Order.desc("ratingAvg"), Sort.Order.desc("ratingCount"), Sort.Order.desc("publishedAt"))
                : Sort.by(Sort.Order.desc("publishedAt"));
        PageRequest page = PageRequest.of(Math.max(criteria.page(), 0), PAGE_SIZE, sort);
        Page<Material> found = materials.search(q, anyType, anyType ? NONE : criteria.typeId(), anyTopic, topics, page)
                .map(mapper::toDomain);
        Map<UUID, String> authors = accountService.displayNames(found.getContent().stream().map(Material::authorId).toList());
        List<SearchHit> hits = found.getContent().stream()
                .map(m -> new SearchHit(m, catalogService.materialTypeName(m.typeId()).orElse("—"),
                        catalogService.topicPath(m.topicId()).orElse(null), authors.get(m.authorId())))
                .toList();
        return new SearchPage(hits, found.getTotalElements(), found.getNumber(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public MaterialDetails details(UUID materialId, UserPrincipal viewer) {
        MaterialEntity material = viewable(materialId, viewer);
        StoredFileEntity file = files.findByMaterialId(materialId).orElse(null);
        TopicPath path = catalogService.topicPath(material.getTopicId()).orElse(null);
        String typeName = catalogService.materialTypeName(material.getTypeId()).orElse("—");
        List<CommentEntity> visibleComments = comments.findByMaterialIdAndStatusOrderByCreatedAtAsc(materialId, CommentStatus.VISIBLE);
        Map<UUID, String> names = accountService.displayNames(
                java.util.stream.Stream.concat(visibleComments.stream().map(CommentEntity::getAuthorId),
                        java.util.stream.Stream.of(material.getAuthorId())).toList());
        List<CommentView> rows = visibleComments.stream()
                .map(c -> new CommentView(c.getId(), names.get(c.getAuthorId()), c.getBody(), c.getCreatedAt(),
                        c.getAuthorId().equals(viewer.id()), c.getUpdatedAt() != null && !c.getUpdatedAt().equals(c.getCreatedAt())))
                .toList();
        Integer myScore = ratings.findByMaterialIdAndUserId(materialId, viewer.id()).map(RatingEntity::getScore).orElse(null);
        ContentView content = contentProviders.stream()
                .filter(p -> p.supports(material.getForm()))
                .findFirst()
                .map(p -> p.render(materialId))
                .orElse(null);
        return new MaterialDetails(mapper.toDomain(material), file == null ? null : mapper.toDomain(file), path, typeName, names.get(material.getAuthorId()), rows, myScore,
                content, material.getAuthorId().equals(viewer.id()),
                viewer.isAdmin() && material.getStatus() != MaterialStatus.REMOVED);
    }

    /** Failo peržiūra arba atsisiuntimas – atsisiuntimų skaičius didinamas vienetu (4FR). */
    public FileDownload download(UUID materialId, UserPrincipal viewer) {
        MaterialEntity material = viewable(materialId, viewer);
        StoredFileEntity file = files.findByMaterialId(materialId)
                .filter(f -> f.getScanStatus() == ScanStatus.CLEAN)
                .orElseThrow(() -> new NotFoundException("Failas nepasiekiamas."));
        Path path = storage.stored(file.getStorageKey());
        if (!path.toFile().exists()) {
            throw new NotFoundException("Failas nepasiekiamas.");
        }
        material.setDownloadCount(material.getDownloadCount() + 1);
        return new FileDownload(path, file.getOriginalName(), file.getMimeType(), file.getSizeBytes());
    }

    // ---------- Vertinimas ir komentarai ----------

    /** Vienas vertinimas vienam vartotojui; pakartotinis vertinimas pakeičia ankstesnį (5FR). */
    public void rate(UUID materialId, UUID userId, int score) {
        if (score < 1 || score > 5) {
            throw new BusinessException("Įvertinimas turi būti nuo 1 iki 5.");
        }
        MaterialEntity material = published(materialId);
        RatingEntity rating = ratings.findByMaterialIdAndUserId(materialId, userId).orElseGet(() -> {
            RatingEntity r = new RatingEntity();
            r.setMaterialId(materialId);
            r.setUserId(userId);
            return r;
        });
        rating.setScore(score);
        rating.setUpdatedAt(clock.instant());
        ratings.saveAndFlush(rating);
        recalculateRating(material);
    }

    private void recalculateRating(MaterialEntity material) {
        material.setRatingAvg(ratings.averageScore(material.getId()));
        material.setRatingCount((int) ratings.countByMaterialId(material.getId()));
    }

    public void addComment(UUID materialId, UUID userId, String body) {
        published(materialId);
        CommentEntity comment = new CommentEntity();
        comment.setMaterialId(materialId);
        comment.setAuthorId(userId);
        comment.setBody(requireCommentBody(body));
        comment.setStatus(CommentStatus.VISIBLE);
        Instant now = clock.instant();
        comment.setCreatedAt(now);
        comment.setUpdatedAt(now);
        comments.save(comment);
    }

    public UUID editComment(UUID commentId, UUID userId, String body) {
        CommentEntity comment = visibleComment(commentId);
        if (!comment.getAuthorId().equals(userId)) {
            throw new ForbiddenException("Redaguoti galima tik savo komentarą.");
        }
        comment.setBody(requireCommentBody(body));
        comment.setUpdatedAt(clock.instant());
        return comment.getMaterialId();
    }

    public UUID deleteComment(UUID commentId, UserPrincipal user) {
        CommentEntity comment = visibleComment(commentId);
        if (!comment.getAuthorId().equals(user.id()) && !user.isAdmin()) {
            throw new ForbiddenException("Pašalinti galima tik savo komentarą.");
        }
        comment.setStatus(CommentStatus.REMOVED);
        comment.setUpdatedAt(clock.instant());
        return comment.getMaterialId();
    }

    @Transactional(readOnly = true)
    public Optional<CommentSummary> findComment(UUID commentId) {
        return comments.findById(commentId).map(mapper::toSummary);
    }

    public void removeCommentByModeration(UUID commentId) {
        comments.findById(commentId).ifPresent(c -> {
            c.setStatus(CommentStatus.REMOVED);
            c.setUpdatedAt(clock.instant());
        });
    }

    // ---------- Užklausos kitiems moduliams ----------

    @Transactional(readOnly = true)
    public Optional<MaterialSummary> find(UUID id) {
        return id == null ? Optional.empty() : materials.findById(id).map(mapper::toSummary);
    }

    @Transactional(readOnly = true)
    public List<MaterialSummary> findAll(Collection<UUID> ids) {
        return mapper.toSummaries(materials.findAllById(ids));
    }

    @Transactional(readOnly = true)
    public List<Material> byAuthor(UUID authorId, MaterialForm form) {
        return mapper.toDomain(form == null
                ? materials.findByAuthorIdAndStatusNotOrderByUpdatedAtDesc(authorId, MaterialStatus.REMOVED)
                : materials.findByAuthorIdAndFormAndStatusNotOrderByUpdatedAtDesc(authorId, form, MaterialStatus.REMOVED));
    }


    @Transactional(readOnly = true)
    public List<MaterialSummary> summariesByAuthor(UUID authorId, MaterialForm form) {
        return mapper.toSummaries(form == null
                ? materials.findByAuthorIdAndStatusNotOrderByUpdatedAtDesc(authorId, MaterialStatus.REMOVED)
                : materials.findByAuthorIdAndFormAndStatusNotOrderByUpdatedAtDesc(authorId, form, MaterialStatus.REMOVED));
    }

    @Transactional(readOnly = true)
    public List<MaterialSummary> summariesByForm(MaterialForm form) {
        return mapper.toSummaries(materials.findByFormAndStatusNotOrderByUpdatedAtDesc(form, MaterialStatus.REMOVED));
    }

    // ---------- Pagalbiniai ----------

    private MaterialEntity load(UUID id) {
        return materials.findById(id).orElseThrow(() -> new NotFoundException("Medžiaga nerasta."));
    }

    /**
     * Paskelbtą medžiagą mato visi; juodraštį – tik autorius; pašalintą – tik administratorius.
     * Teisės neturinčiam vartotojui neatskleidžiama, ar objektas egzistuoja.
     */
    private MaterialEntity viewable(UUID id, UserPrincipal viewer) {
        MaterialEntity material = load(id);
        boolean visible = switch (material.getStatus()) {
            case PUBLISHED -> true;
            case DRAFT -> material.getAuthorId().equals(viewer.id()) || viewer.isAdmin();
            case REMOVED -> viewer.isAdmin();
        };
        if (!visible) {
            throw new NotFoundException("Medžiaga nebepasiekiama.");
        }
        return material;
    }

    private MaterialEntity published(UUID id) {
        MaterialEntity material = load(id);
        if (material.getStatus() != MaterialStatus.PUBLISHED) {
            throw new NotFoundException("Medžiaga nebepasiekiama.");
        }
        return material;
    }

    private CommentEntity visibleComment(UUID id) {
        return comments.findById(id)
                .filter(c -> c.getStatus() == CommentStatus.VISIBLE)
                .orElseThrow(() -> new NotFoundException("Komentaras nerastas."));
    }

    private static void requireAuthor(MaterialEntity material, UUID actorId, String message) {
        if (!material.getAuthorId().equals(actorId)) {
            throw new ForbiddenException(message);
        }
    }

    private void validateMetadata(MaterialMetadata metadata) {
        requireTitle(metadata.title());
        if (metadata.description() != null && metadata.description().length() > 5000) {
            throw new BusinessException("Aprašymas per ilgas (daugiausia 5000 simbolių).");
        }
        if (metadata.topicId() == null || catalogService.topicPath(metadata.topicId()).isEmpty()) {
            throw new BusinessException("Pasirinkite universitetą, studijų programą, dalyką ir temą.");
        }
        if (!catalogService.materialTypeExists(metadata.typeId())) {
            throw new BusinessException("Pasirinkite medžiagos tipą.");
        }
        if (!metadata.rightsConfirmed()) {
            throw new BusinessException("Patvirtinkite, kad turite teisę dalintis šiuo turiniu.");
        }
    }

    private static void applyMetadata(MaterialEntity material, MaterialMetadata metadata) {
        material.setTitle(metadata.title().trim());
        material.setDescription(metadata.description() == null ? null : metadata.description().trim());
        material.setTopicId(metadata.topicId());
        material.setTypeId(metadata.typeId());
        material.setRightsConfirmed(metadata.rightsConfirmed());
    }

    private static String requireTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new BusinessException("Pavadinimas privalomas.");
        }
        if (title.trim().length() > 200) {
            throw new BusinessException("Pavadinimas per ilgas (daugiausia 200 simbolių).");
        }
        return title.trim();
    }

    private static String requireCommentBody(String body) {
        if (body == null || body.isBlank()) {
            throw new BusinessException("Komentaras negali būti tuščias.");
        }
        if (body.length() > 2000) {
            throw new BusinessException("Komentaras per ilgas (daugiausia 2000 simbolių).");
        }
        return body.trim();
    }

    private static String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String cleanFileName(String name) {
        String base = name == null ? "failas" : Path.of(name).getFileName().toString();
        return base.replaceAll("[\\r\\n\"]", "_");
    }

}
