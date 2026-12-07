package lt.vgtu.konspektai.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;

import org.junit.jupiter.api.Test;

/**
 * ADMIN-SPEC.md (ADM-1..ADM-5): administratoriaus matomumas ir greitas šalinimas.
 * Testai ieško loginių spragų: pakartotinis šalinimas, rinkinių šalinimas per API, įvertinimai/komentarai
 * pašalintai medžiagai ir kt. Nesėkmės gali būti tiek testo, tiek programos klaidos – žr. ataskaitą.
 */
class AdminVisibilityE2eTest extends E2eSupport {

    private static final ZoneId VILNIUS = ZoneId.of("Europe/Vilnius");

    private static Locator rowWith(Page page, String testId, String text) {
        return page.getByTestId(testId).filter(new Locator.FilterOptions().setHasText(text));
    }

    private static String idOf(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private void searchFor(Page page, String query) {
        page.navigate("/materials?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
    }

    /** Studentas sukuria nepaskelbtą kortelių rinkinį su viena kortele; grąžina kelią /flashcards/{id}. */
    private String createUnpublishedSet(Page student, String title, String question, String answer) {
        student.navigate("/flashcards");
        student.getByTestId("set-title").fill(title);
        student.getByTestId("set-create").click();
        assertThat(student.getByTestId("set-heading")).hasText(title);
        student.getByTestId("new-question").fill(question);
        student.getByTestId("new-answer").fill(answer);
        student.getByTestId("add-card").click();
        assertThat(student.getByTestId("card")).hasCount(1);
        return URI.create(student.url()).getPath();
    }

    /** Kvietimas su XSRF antrašte iš prisijungusio puslapio (kaip api.ts); grąžina HTTP statusą. */
    private int apiStatus(Page page, String method, String path, String jsonBody) {
        Object status = page.evaluate("""
                async ([m, p, b]) => {
                  const cookie = document.cookie.split('; ').find(c => c.startsWith('XSRF-TOKEN='));
                  const token = cookie ? decodeURIComponent(cookie.substring('XSRF-TOKEN='.length)) : '';
                  const r = await fetch(p, { method: m, credentials: 'same-origin',
                    headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': token }, body: b });
                  return r.status;
                }
                """, Arrays.asList(method, path, jsonBody));
        return ((Number) status).intValue();
    }

    @Test
    void adminSeesOtherStudentsUnpublishedSetAndOpensStudyPage() {
        Page student = newPage();
        registerAndLogin(student, "set-owner", "Kortelių Autorė");
        String title = "Privatus rinkinys " + System.nanoTime();
        String setPath = createUnpublishedSet(student, title, "Kas yra ORM?", "Objektinis-relacinis susiejimas");

        Page admin = adminPage();
        admin.navigate("/flashcards");
        admin.getByTestId("sets-tab-all").click();
        Locator row = rowWith(admin, "admin-set-row", title);
        assertThat(row).isVisible();
        assertThat(row).containsText("Kortelių Autorė");
        row.locator("a[href='" + setPath + "/study']").click();
        assertThat(admin.getByTestId("study-pos")).hasText("1");
        assertThat(admin.getByTestId("study-question").first()).hasText("Kas yra ORM?");
    }

    @Test
    void studentCannotSeeAllSetsTabOrOpenOthersUnpublishedSet() {
        Page owner = newPage();
        registerAndLogin(owner, "set-hidden", "Paslėptas Autorius");
        String title = "Nematomas rinkinys " + System.nanoTime();
        String setPath = createUnpublishedSet(owner, title, "Klausimas", "Atsakymas");
        String setId = idOf(setPath);

        Page other = newPage();
        registerAndLogin(other, "set-snoop", "Smalsuolis");
        other.navigate("/flashcards");
        assertThat(other.getByTestId("sets-tab-all")).hasCount(0);
        assertThat(other.getByTestId("admin-set-row")).hasCount(0);
        assertThat(rowWith(other, "set-row", title)).hasCount(0);
        assertThat(apiStatus(other, "GET", "/api/flashcards/" + setId + "/study", null)).isEqualTo(404);
        assertThat(apiStatus(other, "GET", "/api/admin/flashcards", null)).isEqualTo(403);
        other.navigate(setPath + "/study");
        assertThat(other.getByTestId("study-pos")).hasCount(0);
    }

    @Test
    void adminQuickRemovesMaterialFromSearchAfterConfirm() {
        Page student = newPage();
        registerAndLogin(student, "quick-author", "Medžiagos Autorius");
        String title = "Šalintina medžiaga " + System.nanoTime();
        String path = uploadMaterial(student, title, "salinama.txt", "Turinys");

        Page admin = adminPage();
        searchFor(admin, title);
        assertThat(admin.getByTestId("result-count")).hasText("Rasta: 1");
        rowWith(admin, "result", title).getByTestId("admin-remove-material").click();
        confirm(admin);
        assertThat(admin.getByTestId("flash-success")).hasText("Medžiaga pašalinta.");
        assertThat(rowWith(admin, "result", title)).hasCount(0);
        assertThat(admin.getByTestId("result-count")).hasText("Rasta: 0");

        // Studentui medžiaga nebepasiekiama, paieška jos neberodo
        assertErrorPage(student, path, 404);
        assertThat(student.getByTestId("error-message")).hasText("Medžiaga nebepasiekiama.");
        searchFor(student, title);
        assertThat(rowWith(student, "result", title)).hasCount(0);

        // Audito žurnale – įrašas
        admin.navigate("/admin/audit");
        assertThat(rowWith(admin, "audit-row", "MATERIAL_REMOVED_BY_ADMIN").first()).isVisible();
    }

    @Test
    void adminCancellingConfirmDoesNotRemoveMaterial() {
        Page student = newPage();
        registerAndLogin(student, "cancel-author", "Atšaukimo Autorius");
        String title = "Neištrinama medžiaga " + System.nanoTime();
        String path = uploadMaterial(student, title, "lieka.txt", "Turinys lieka");

        Page admin = adminPage();
        searchFor(admin, title);
        rowWith(admin, "result", title).getByTestId("admin-remove-material").click();
        admin.getByTestId("confirm-cancel").click();
        assertThat(admin.getByTestId("flash-success")).hasCount(0);
        assertThat(rowWith(admin, "result", title)).hasCount(1);

        student.navigate(path);
        assertThat(student.getByTestId("material-title")).hasText(title);
    }

    @Test
    void adminDeletesMaterialFromDetailPageAndReturnsToSearch() {
        Page student = newPage();
        registerAndLogin(student, "detail-author", "Detalių Autorius");
        String title = "Detalės šalinimas " + System.nanoTime();
        String path = uploadMaterial(student, title, "detale.txt", "Turinys");

        Page admin = adminPage();
        admin.navigate(path);
        assertThat(admin.getByTestId("admin-delete-material")).isVisible();
        admin.getByTestId("admin-delete-material").click();
        confirm(admin);
        assertThat(admin.getByTestId("flash-success")).hasText("Medžiaga pašalinta.");
        assertThat(admin).hasURL(Pattern.compile(".*/materials$"));

        // Pašalintos medžiagos detalėje administravimo mygtuko nebėra
        admin.navigate(path);
        assertThat(admin.getByTestId("admin-delete-material")).hasCount(0);
        assertErrorPage(student, path, 404);
    }

    @Test
    void studentsNeverSeeAdminRemoveControls() {
        Page author = newPage();
        registerAndLogin(author, "ctrl-author", "Kontrolės Autorius");
        String title = "Kontrolės medžiaga " + System.nanoTime();
        String path = uploadMaterial(author, title, "kontrole.txt", "Turinys");

        Page student = newPage();
        registerAndLogin(student, "ctrl-student", "Eilinis Studentas");
        searchFor(student, title);
        assertThat(rowWith(student, "result", title)).hasCount(1);
        assertThat(student.getByTestId("admin-remove-material")).hasCount(0);

        student.navigate(path);
        assertThat(student.getByTestId("material-title")).hasText(title);
        assertThat(student.getByTestId("admin-delete-material")).hasCount(0);

        student.navigate("/flashcards");
        assertThat(student.getByTestId("admin-remove-set")).hasCount(0);
    }

    @Test
    void adminRemovesFlashcardSetFromAdminTab() {
        Page owner = newPage();
        registerAndLogin(owner, "set-del", "Rinkinio Savininkas");
        String title = "Šalinamas rinkinys " + System.nanoTime();
        String setPath = createUnpublishedSet(owner, title, "Q", "A");

        Page admin = adminPage();
        admin.navigate("/flashcards");
        admin.getByTestId("sets-tab-all").click();
        rowWith(admin, "admin-set-row", title).getByTestId("admin-remove-set").click();
        confirm(admin);
        assertThat(admin.getByTestId("flash-success")).hasText("Rinkinys pašalintas.");
        assertThat(rowWith(admin, "admin-set-row", title)).hasCount(0);

        owner.navigate("/flashcards");
        assertThat(rowWith(owner, "set-row", title)).hasCount(0);
        owner.navigate(setPath + "/study");
        assertThat(owner.getByTestId("study-pos")).hasCount(0);
    }

    @Test
    void removingAlreadyRemovedMaterialFromStaleSearchIsRejected() {
        Page student = newPage();
        registerAndLogin(student, "stale-author", "Pasenusi Autorė");
        String title = "Pasenusi paieška " + System.nanoTime();
        String path = uploadMaterial(student, title, "pasenusi.txt", "Turinys");

        Page staleAdmin = adminPage();
        searchFor(staleAdmin, title);
        assertThat(rowWith(staleAdmin, "result", title)).hasCount(1);

        // Kitas administratorius pašalina tą pačią medžiagą iš detalės puslapio
        Page otherAdmin = adminPage();
        otherAdmin.navigate(path);
        otherAdmin.getByTestId("admin-delete-material").click();
        confirm(otherAdmin);
        assertThat(otherAdmin.getByTestId("flash-success")).hasText("Medžiaga pašalinta.");

        // Senas sąrašas dar rodo medžiagą – pakartotinis šalinimas turi būti atmestas, o ne sėkmingas
        rowWith(staleAdmin, "result", title).getByTestId("admin-remove-material").click();
        confirm(staleAdmin);
        assertThat(staleAdmin.getByTestId("flash-error")).isVisible();
    }

    @Test
    void adminRemovalOfRemovedMaterialDoesNotWriteSecondAuditEntry() {
        Page student = newPage();
        registerAndLogin(student, "audit-author", "Audito Autorė");
        String title = "Dvigubas auditas " + System.nanoTime();
        String path = uploadMaterial(student, title, "auditas.txt", "Turinys");
        String apiPath = "/api/admin" + path;

        Page admin = adminPage();
        assertThat(apiStatus(admin, "DELETE", apiPath, null)).isEqualTo(200);
        // Antras šalinimas: medžiaga jau pašalinta – turi būti atmestas, be naujo audito įrašo
        assertThat(apiStatus(admin, "DELETE", apiPath, null)).isEqualTo(404);
        admin.navigate("/admin/audit");
        assertThat(rowWith(admin, "audit-row", "MATERIAL_REMOVED_BY_ADMIN").first()).isVisible();
    }

    @Test
    void ratingAndCommentingRemovedMaterialAreRejected() {
        Page student = newPage();
        registerAndLogin(student, "rate-author", "Vertinimo Autorius");
        String title = "Pašalinta vertinimui " + System.nanoTime();
        String path = uploadMaterial(student, title, "vertinimas.txt", "Turinys");

        Page admin = adminPage();
        admin.navigate(path);
        admin.getByTestId("admin-delete-material").click();
        confirm(admin);
        assertThat(admin.getByTestId("flash-success")).hasText("Medžiaga pašalinta.");

        Page reader = newPage();
        registerAndLogin(reader, "rate-reader", "Skaitytojas");
        assertThat(apiStatus(reader, "PUT", "/api" + path + "/rating", "{\"score\":5}")).isEqualTo(404);
        assertThat(apiStatus(reader, "POST", "/api" + path + "/comments", "{\"body\":\"Labas\"}")).isEqualTo(404);
    }

    @Test
    void flashcardDeleteEndpointRefusesNonFlashcardMaterial() {
        Page student = newPage();
        registerAndLogin(student, "fc-endpoint", "Failų Autorius");
        String title = "Ne rinkinys " + System.nanoTime();
        String path = uploadMaterial(student, title, "failas.txt", "Turinys");

        Page admin = adminPage();
        // Kortelių rinkinio endpointas neturi šalinti failinės medžiagos
        assertThat(apiStatus(admin, "DELETE", "/api/flashcards" + path.substring("/materials".length()), null))
                .isEqualTo(404);
        admin.navigate(path);
        assertThat(admin.getByTestId("material-title")).hasText(title);
    }

    @Test
    void adminCalendarShowsGroupAssessmentOfGroupAdminIsNotIn() {
        Page author = newPage();
        registerAndLogin(author, "cal-group", "Grupės Autorė");
        author.navigate("/groups");
        author.locator("tr[data-group='PRIf-23/2'] [data-testid=group-join]").click();
        String title = "Grupės atsiskaitymas " + System.nanoTime();
        LocalDateTime due = LocalDateTime.now(VILNIUS).plusDays(5);
        author.navigate("/calendar");
        author.getByTestId("as-title").fill(title);
        author.getByTestId("as-subject").selectOption(new SelectOption().setLabel(SUBJECT));
        author.getByTestId("as-due").fill(due.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")));
        author.getByTestId("as-group").check();
        author.getByTestId("as-group-id").selectOption(new SelectOption().setLabel("PRIf-23/2"));
        author.getByTestId("as-submit").click();
        assertThat(author.getByTestId("flash-success")).hasText("Atsiskaitymas išsaugotas.");

        Page admin = adminPage();
        admin.navigate("/calendar?month=" + due.toLocalDate().toString().substring(0, 7));
        assertThat(rowWith(admin, "entry", title)).isVisible();
    }

    @Test
    void adminCanPreviewAnyNoteButNotEditIt() {
        Page owner = newPage();
        registerAndLogin(owner, "note-owner", "Konspektų Autorė");
        owner.navigate("/notes");
        String marker = "Adminas-mato-" + System.nanoTime();
        owner.getByTestId("note-title").fill("Privatus konspektas");
        owner.getByTestId("note-create").click();
        waitSaved(owner);
        owner.getByTestId("note-content").click();
        owner.keyboard().type(marker);
        waitSaved(owner);
        String notePath = URI.create(owner.url()).getPath();

        Page admin = adminPage();
        admin.navigate(notePath);
        admin.getByTestId("preview-toggle").click();
        assertThat(admin.getByTestId("note-preview")).containsText(marker);

        int editors = admin.getByTestId("note-content").count();
        assertThat(editors == 0 || !admin.getByTestId("note-content").isEditable()).isTrue();
    }

    @Test
    void adminCannotChangeOthersNoteOverApi() {
        Page owner = newPage();
        registerAndLogin(owner, "note-api", "API Autorė");
        owner.navigate("/notes");
        owner.getByTestId("note-title").fill("API konspektas");
        owner.getByTestId("note-create").click();
        waitSaved(owner);
        String noteId = idOf(URI.create(owner.url()).getPath());

        Page admin = adminPage();
        assertThat(apiStatus(admin, "GET", "/api/notes/" + noteId + "/preview", null)).isEqualTo(200);
        assertThat(apiStatus(admin, "POST", "/api/notes/" + noteId + "/publish", null)).isNotEqualTo(200);
    }
}
