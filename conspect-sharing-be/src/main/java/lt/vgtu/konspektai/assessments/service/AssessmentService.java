package lt.vgtu.konspektai.assessments.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.account.service.AccountService;
import lt.vgtu.konspektai.assessments.domain.Assessment;
import lt.vgtu.konspektai.assessments.domain.AssessmentDetail;
import lt.vgtu.konspektai.assessments.domain.AssessmentInput;
import lt.vgtu.konspektai.assessments.domain.CalendarEntry;
import lt.vgtu.konspektai.assessments.domain.CalendarMonth;
import lt.vgtu.konspektai.assessments.domain.EffectiveReminder;
import lt.vgtu.konspektai.assessments.domain.ReminderSettings;
import lt.vgtu.konspektai.assessments.entity.AssessmentEntity;
import lt.vgtu.konspektai.assessments.entity.AssessmentEntityMapper;
import lt.vgtu.konspektai.assessments.entity.ReminderOverrideEntity;
import lt.vgtu.konspektai.assessments.entity.ReminderPreferenceEntity;
import lt.vgtu.konspektai.assessments.repository.AssessmentRepository;
import lt.vgtu.konspektai.assessments.repository.ReminderOverrideRepository;
import lt.vgtu.konspektai.assessments.repository.ReminderPreferenceRepository;
import lt.vgtu.konspektai.catalog.domain.CatalogItem;
import lt.vgtu.konspektai.catalog.service.CatalogService;
import lt.vgtu.konspektai.shared.BusinessException;
import lt.vgtu.konspektai.shared.ForbiddenException;
import lt.vgtu.konspektai.shared.NotFoundException;
import lt.vgtu.konspektai.shared.TimeFormatter;
import lt.vgtu.konspektai.shared.UserPrincipal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bendri grupės ir asmeniniai atsiskaitymai, kalendorius bei priminimų nustatymai (10FR–12FR).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class AssessmentService {

    public static final int MAX_REMINDER_MINUTES = 30 * 24 * 60;
    private static final UUID NONE = new UUID(0, 0);

    private final AssessmentRepository assessments;
    private final ReminderPreferenceRepository preferences;
    private final ReminderOverrideRepository overrides;
    private final AssessmentEntityMapper mapper;
    private final CatalogService catalogService;
    private final AccountService accountService;
    private final Clock clock;

    public UUID create(UserPrincipal me, AssessmentInput input) {
        AssessmentEntity a = new AssessmentEntity();
        a.setAuthorId(me.id());
        a.setStatus(Assessment.Status.SCHEDULED);
        a.setVersion(1);
        a.setCreatedAt(clock.instant());
        apply(a, me, input);
        assessments.save(a);
        return a.getId();
    }

    public void update(UUID id, UserPrincipal me, AssessmentInput input) {
        AssessmentEntity a = editable(id, me);
        Instant previousDue = a.getDueAt();
        apply(a, me, input);
        if (!a.getDueAt().equals(previousDue)) {
            a.setVersion(a.getVersion() + 1);
        }
    }

    public void cancel(UUID id, UserPrincipal me) {
        AssessmentEntity a = editable(id, me);
        a.setStatus(Assessment.Status.CANCELLED);
        a.setVersion(a.getVersion() + 1);
    }

    /** Mėnesio kalendorius vartotojo laiko juostoje: pilnos savaitės nuo pirmadienio iki sekmadienio. */
    @Transactional(readOnly = true)
    public CalendarMonth calendarMonth(UserPrincipal me, YearMonth requested) {
        ZoneId zone = me.zone();
        LocalDate today = LocalDate.now(clock.withZone(zone));
        YearMonth month = requested == null ? YearMonth.from(today) : requested;
        LocalDate gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate gridEnd = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).plusDays(1);
        List<List<LocalDate>> weeks = new ArrayList<>();
        for (LocalDate monday = gridStart; monday.isBefore(gridEnd); monday = monday.plusDays(7)) {
            weeks.add(monday.datesUntil(monday.plusDays(7)).toList());
        }
        List<CalendarEntry> entries = calendar(me, gridStart.atStartOfDay(zone).toInstant(),
                gridEnd.atStartOfDay(zone).toInstant());
        return new CalendarMonth(month, today, weeks, entries, catalogService.groupsOf(me.id()), catalogService.tree().subjects());
    }

    @Transactional(readOnly = true)
    public List<CalendarEntry> calendar(UserPrincipal me, Instant from, Instant to) {
        UUID userId = me.id();
        List<UUID> groupIds = catalogService.groupsOf(userId).stream().map(CatalogItem::id).toList();
        Instant now = clock.instant();
        List<AssessmentEntity> rows = me.isAdmin()
                ? assessments.visibleToAdmin(userId, from, to)
                : assessments.visible(userId, groupIds.isEmpty() ? List.of(NONE) : groupIds, from, to);
        return rows.stream()
                .map(mapper::toDomain)
                .map(a -> new CalendarEntry(a,
                        catalogService.subjectName(a.subjectId()).orElse("—"),
                        catalogService.group(a.groupId()).map(CatalogItem::name).orElse(null),
                        a.authorId().equals(userId),
                        a.statusLabel(now)))
                .toList();
    }

    @Transactional(readOnly = true)
    public AssessmentDetail detail(UUID id, UserPrincipal me) {
        Assessment a = visible(id, me);
        EffectiveReminder effective = overrides.findByUserIdAndAssessmentId(me.id(), id)
                .map(mapper::toEffective)
                .orElseGet(() -> mapper.toEffective(preference(me.id()), false));
        return new AssessmentDetail(a,
                catalogService.subjectName(a.subjectId()).orElse("—"),
                catalogService.group(a.groupId()).map(CatalogItem::name).orElse(null),
                accountService.displayName(a.authorId()),
                a.authorId().equals(me.id()) && !a.isCancelled(),
                a.statusLabel(clock.instant()),
                effective,
                catalogService.groupsOf(me.id()),
                catalogService.tree().subjects());
    }

    @Transactional(readOnly = true)
    public ReminderSettings preference(UUID userId) {
        return mapper.toSettings(preferences.findById(userId).orElseGet(() -> ReminderPreferenceEntity.defaults(userId)));
    }

    public void savePreference(UUID userId, ReminderSettings settings) {
        validateReminder(settings);
        ReminderPreferenceEntity p = preferences.findById(userId).orElseGet(() -> ReminderPreferenceEntity.defaults(userId));
        mapper.update(p, settings);
        preferences.save(p);
    }

    public void saveOverride(UUID assessmentId, UserPrincipal me, ReminderSettings settings) {
        visible(assessmentId, me);
        validateReminder(settings);
        ReminderOverrideEntity o = overrides.findByUserIdAndAssessmentId(me.id(), assessmentId).orElseGet(() -> {
            ReminderOverrideEntity n = new ReminderOverrideEntity();
            n.setUserId(me.id());
            n.setAssessmentId(assessmentId);
            return n;
        });
        mapper.update(o, settings);
        overrides.save(o);
    }

    public void clearOverride(UUID assessmentId, UUID userId) {
        overrides.findByUserIdAndAssessmentId(userId, assessmentId).ifPresent(overrides::delete);
    }

    @Transactional(readOnly = true)
    public Optional<Assessment> find(UUID id) {
        return id == null ? Optional.empty() : assessments.findById(id).map(mapper::toDomain);
    }

    /** Asmeninį atsiskaitymą mato tik autorius, grupės – tik grupės nariai (3NFR, 11FR). */
    @Transactional(readOnly = true)
    public boolean canView(UUID userId, UUID assessmentId) {
        return find(assessmentId).map(a -> canView(userId, a)).orElse(false);
    }

    public boolean canView(UUID userId, Assessment a) {
        if (a.visibility() == Assessment.Visibility.PERSONAL) {
            return a.authorId().equals(userId);
        }
        return catalogService.isMember(userId, a.groupId());
    }

    /** Administratorius mato visus atsiskaitymus (ADM-1). */
    @Transactional(readOnly = true)
    public boolean canView(UserPrincipal me, UUID assessmentId) {
        return find(assessmentId).map(a -> canView(me, a)).orElse(false);
    }

    public boolean canView(UserPrincipal me, Assessment a) {
        return me.isAdmin() || canView(me.id(), a);
    }

    private Assessment visible(UUID id, UserPrincipal me) {
        Assessment a = find(id).orElseThrow(() -> new NotFoundException("Atsiskaitymas nerastas."));
        if (!canView(me, a)) {
            throw new ForbiddenException("Šis atsiskaitymas jums nematomas.");
        }
        return a;
    }

    private AssessmentEntity editable(UUID id, UserPrincipal me) {
        AssessmentEntity a = assessments.findById(id).orElseThrow(() -> new NotFoundException("Atsiskaitymas nerastas."));
        if (!a.getAuthorId().equals(me.id())) {
            throw new ForbiddenException("Keisti atsiskaitymą gali tik jį įvedęs studentas.");
        }
        if (a.getStatus() == Assessment.Status.CANCELLED) {
            throw new BusinessException("Atsiskaitymas atšauktas.");
        }
        return a;
    }

    private void apply(AssessmentEntity a, UserPrincipal me, AssessmentInput input) {
        if (input.title() == null || input.title().isBlank()) {
            throw new BusinessException("Pavadinimas privalomas.");
        }
        if (input.title().trim().length() > 200) {
            throw new BusinessException("Pavadinimas per ilgas.");
        }
        if (!catalogService.subjectExists(input.subjectId())) {
            throw new BusinessException("Pasirinkite dalyką.");
        }
        if (input.dueAt() == null) {
            throw new BusinessException("Nurodykite atsiskaitymo datą ir laiką.");
        }
        if (input.group()) {
            if (input.groupId() == null) {
                throw new BusinessException("Pasirinkite studijų grupę.");
            }
            if (!catalogService.isMember(me.id(), input.groupId())) {
                throw new ForbiddenException("Grupės atsiskaitymą gali įvesti tik tos grupės narys.");
            }
            a.setVisibility(Assessment.Visibility.GROUP);
            a.setGroupId(input.groupId());
        } else {
            a.setVisibility(Assessment.Visibility.PERSONAL);
            a.setGroupId(null);
        }
        a.setTitle(input.title().trim());
        a.setSubjectId(input.subjectId());
        a.setDueAt(TimeFormatter.parseLocal(input.dueAt(), me.zone()));
    }

    private static void validateReminder(ReminderSettings s) {
        if (s.minutesBefore() <= 0 || s.minutesBefore() > MAX_REMINDER_MINUTES) {
            throw new BusinessException("Priminimo laikas turi būti nuo 1 minutės iki 30 dienų.");
        }
        if (s.enabled() && !s.email() && !s.platform()) {
            throw new BusinessException("Pasirinkite bent vieną priminimo būdą.");
        }
    }
}
