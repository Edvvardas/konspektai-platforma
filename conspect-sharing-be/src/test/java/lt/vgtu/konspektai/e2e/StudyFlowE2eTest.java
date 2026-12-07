package lt.vgtu.konspektai.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import java.net.URI;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;

import org.junit.jupiter.api.Test;

/**
 * Kortelių rinkinio redagavimas klaviatūra (kortelių kūrimas, redagavimas, trynimas su anuliavimu),
 * kartojimo režimo klavišai ir konspekto → kortelės srautas.
 */
class StudyFlowE2eTest extends E2eSupport {

    private static final Pattern FLIPPED = Pattern.compile(".*flipped.*");

    private String createSet(Page page, String title) {
        page.navigate("/flashcards");
        page.getByTestId("set-title").fill(title);
        page.getByTestId("set-create").click();
        assertThat(page.getByTestId("set-heading")).hasText(title);
        return URI.create(page.url()).getPath();
    }

    /** Kortelė be laukimo: klausimas → Tab → atsakymas → Enter (kaip greitas klaviatūros darbas). */
    private static void typeCardFast(Page page, String question, String answer) {
        page.keyboard().type(question);
        page.keyboard().press("Tab");
        page.keyboard().type(answer);
        page.keyboard().press("Enter");
    }

    /** Kortelė su sinchronizacija: laukia, kol kortelė atsiranda sąraše. */
    private static void addCard(Page page, String question, String answer, int expectedCount) {
        page.getByTestId("new-question").click();
        typeCardFast(page, question, answer);
        assertThat(page.getByTestId("card")).hasCount(expectedCount);
    }

    // ----- Kortelių kūrimas klaviatūra -----

    @Test
    void enterSavesCardAndFocusReturnsToQuestion_threeFastCardsAllPersistAfterReload() {
        Page page = newPage();
        registerAndLogin(page, "fastcards", "Greitas");
        String path = createSet(page, "Greitos kortelės");

        // Be tarpinio laukimo: kiekviena kortelė įvedama iškart po ankstesnio Enter
        typeCardFast(page, "Q1 Kas yra SQL?", "A1 Užklausų kalba");
        typeCardFast(page, "Q2 Kas yra PK?", "A2 Pagrindinis raktas");
        typeCardFast(page, "Q3 Kas yra FK?", "A3 Užsienio raktas");

        assertThat(page.getByTestId("card")).hasCount(3);
        assertThat(page.getByTestId("new-question")).isFocused();
        assertThat(page.getByTestId("new-question")).hasValue("");
        assertThat(page.getByTestId("new-answer")).hasValue("");

        page.navigate(path);
        assertThat(page.getByTestId("card")).hasCount(3);
        assertThat(page.getByTestId("card").nth(0)).containsText("Q1 Kas yra SQL?");
        assertThat(page.getByTestId("card").nth(1)).containsText("Q2 Kas yra PK?");
        assertThat(page.getByTestId("card").nth(2)).containsText("Q3 Kas yra FK?");
    }

    @Test
    void enterFollowedByQuickSecondEnterDoesNotDuplicateCard() {
        Page page = newPage();
        registerAndLogin(page, "dupcards", "Dvigubas");
        String path = createSet(page, "Dvigubas Enter");

        page.getByTestId("new-question").fill("Ar Enter dubliuoja?");
        page.getByTestId("new-answer").fill("Ne");
        page.getByTestId("new-answer").focus();
        page.keyboard().press("Enter");
        page.keyboard().press("Enter");
        page.waitForTimeout(1500); // leidžiame abiem užklausoms pasiekti serverį

        page.navigate(path);
        assertThat(page.getByTestId("card")).hasCount(1);
    }

    @Test
    void shiftEnterInsertsNewlineInsteadOfSaving() {
        Page page = newPage();
        registerAndLogin(page, "newline", "Eilutininkas");
        createSet(page, "Eilutės");

        page.getByTestId("new-question").fill("Kelios eilutės?");
        page.getByTestId("new-answer").click();
        page.keyboard().type("pirma");
        page.keyboard().press("Shift+Enter");
        page.keyboard().type("antra");

        assertThat(page.getByTestId("new-answer")).hasValue("pirma\nantra");
        assertThat(page.getByTestId("card")).hasCount(0);

        page.keyboard().press("Enter");
        assertThat(page.getByTestId("card")).hasCount(1);
        assertThat(page.getByTestId("card").first()).containsText("antra");
    }

    @Test
    void emptyQuestionOrAnswerIsNotSaved() {
        Page page = newPage();
        registerAndLogin(page, "emptycard", "Tuščiakalbis");
        createSet(page, "Tuščios kortelės");

        page.getByTestId("new-answer").fill("Atsakymas be klausimo");
        page.getByTestId("new-answer").press("Enter");
        assertThat(page.getByTestId("flash-error")).hasText("Kortelė turi turėti klausimą ir atsakymą.");

        page.getByTestId("new-question").fill("   ");
        page.getByTestId("new-answer").fill("Tik tarpai klausime");
        page.getByTestId("new-answer").press("Enter");
        assertThat(page.getByTestId("flash-error")).hasText("Kortelė turi turėti klausimą ir atsakymą.");

        assertThat(page.getByTestId("card")).hasCount(0);
    }

    // ----- Kortelės redagavimas vietoje -----

    @Test
    void inlineEditSavesWithCtrlEnterAndEscRestoresOldText() {
        Page page = newPage();
        registerAndLogin(page, "inline", "Redaktorius");
        String path = createSet(page, "Redagavimas");
        addCard(page, "Klausimas senas", "Atsakymas senas", 1);

        // Ctrl+Enter išsaugo
        page.getByTestId("card").first().getByText("Klausimas senas").click();
        Locator q = page.getByTestId("card").first().getByLabel("Klausimas");
        q.fill("Klausimas naujas");
        q.press("Control+Enter");
        assertThat(page.getByTestId("card").first()).containsText("Klausimas naujas");
        page.navigate(path);
        assertThat(page.getByTestId("card").first()).containsText("Klausimas naujas");

        // Esc atšaukia: rodomas senas (išsaugotas) tekstas, nauja reikšmė neįrašoma
        page.getByTestId("card").first().getByText("Klausimas naujas").click();
        Locator q2 = page.getByTestId("card").first().getByLabel("Klausimas");
        q2.fill("Nepatvirtintas tekstas");
        q2.press("Escape");
        assertThat(page.getByTestId("card").first()).containsText("Klausimas naujas");
        assertThat(page.getByTestId("card").first()).not().containsText("Nepatvirtintas tekstas");
        page.navigate(path);
        assertThat(page.getByTestId("card").first()).containsText("Klausimas naujas");
        assertThat(page.getByTestId("card").first()).not().containsText("Nepatvirtintas tekstas");
    }

    // ----- Trynimas su anuliavimu -----

    @Test
    void deleteThenUndoRestoresCardAndSurvivesReload() {
        Page page = newPage();
        registerAndLogin(page, "undo", "Anuliuotojas");
        String path = createSet(page, "Anuliavimas");
        addCard(page, "Pirma kortelė", "A1", 1);
        addCard(page, "Antra kortelė", "A2", 2);

        page.getByTestId("card").filter(new Locator.FilterOptions().setHasText("Pirma kortelė"))
                .getByTestId("card-delete").click();
        assertThat(page.getByTestId("card")).hasCount(1);
        assertThat(page.getByTestId("card-undo-toast")).isVisible();

        page.getByTestId("card-undo").click();
        assertThat(page.getByTestId("card")).hasCount(2);

        page.navigate(path);
        assertThat(page.getByTestId("card")).hasCount(2);
        assertThat(page.getByTestId("card").filter(new Locator.FilterOptions().setHasText("Pirma kortelė"))).hasCount(1);
    }

    @Test
    void deleteWithoutUndoIsGoneAfterSnackbarTimeout() {
        Page page = newPage();
        registerAndLogin(page, "timeout", "Laiko");
        String path = createSet(page, "Trynimas");
        addCard(page, "Trinama kortelė", "A1", 1);
        addCard(page, "Lieka kortelė", "A2", 2);

        page.getByTestId("card").filter(new Locator.FilterOptions().setHasText("Trinama kortelė"))
                .getByTestId("card-delete").click();
        assertThat(page.getByTestId("card")).hasCount(1);
        assertThat(page.getByTestId("card-undo-toast")).isHidden();

        page.navigate(path);
        assertThat(page.getByTestId("card")).hasCount(1);
        assertThat(page.getByTestId("card").first()).containsText("Lieka kortelė");
    }

    @Test
    void pendingDeleteIsCommittedWhenNavigatingAwayImmediately() {
        Page page = newPage();
        registerAndLogin(page, "leave", "Išeinantis");
        String path = createSet(page, "Išėjimas");
        addCard(page, "Ištrinama skubiai", "A1", 1);

        page.getByTestId("card-delete").click();
        assertThat(page.getByTestId("card")).hasCount(0);

        // Išeiname iš redaktoriaus (SPA navigacija) iškart – anuliavimo laukas turi būti įvykdytas
        Response deleteResponse = page.waitForResponse(
                r -> "DELETE".equals(r.request().method()) && r.url().contains("/cards/"),
                () -> page.evaluate("() => { history.pushState({}, '', '/flashcards'); "
                        + "window.dispatchEvent(new PopStateEvent('popstate')); }"));
        org.junit.jupiter.api.Assertions.assertEquals(200, deleteResponse.status());

        page.navigate(path);
        assertThat(page.getByTestId("card")).hasCount(0);
    }

    // ----- Kartojimo režimas -----

    @Test
    void studyModeSpaceEnterAndArrowsNavigateWithCorrectProgress() {
        Page page = newPage();
        registerAndLogin(page, "study", "Kartojantis");
        createSet(page, "Kartojimas");
        addCard(page, "K1", "A1", 1);
        addCard(page, "K2", "A2", 2);
        addCard(page, "K3", "A3", 3);

        page.getByTestId("study").click();
        assertThat(page.getByTestId("study-pos")).hasText("1");
        assertThat(page.getByTestId("study-question").first()).hasText("K1");
        page.evaluate("() => document.activeElement && document.activeElement.blur()");

        page.keyboard().press("Space");
        assertThat(page.getByTestId("study-card")).hasClass(FLIPPED);
        page.keyboard().press("Enter");
        assertThat(page.getByTestId("study-card")).not().hasClass(FLIPPED);

        page.keyboard().press("ArrowRight");
        assertThat(page.getByTestId("study-pos")).hasText("2");
        assertThat(page.getByTestId("study-question").first()).hasText("K2");
        page.keyboard().press("ArrowRight");
        assertThat(page.getByTestId("study-pos")).hasText("3");
        assertThat(page.getByTestId("study-question").first()).hasText("K3");

        // Pabaigoje rodoma „Kortelė 3 / 3“; toliau – ciklas į pradžią (esama elgsena)
        assertThat(page.getByTestId("study-pos")).hasText("3");
        page.keyboard().press("ArrowRight");
        assertThat(page.getByTestId("study-pos")).hasText("1");

        page.keyboard().press("ArrowLeft");
        assertThat(page.getByTestId("study-pos")).hasText("3");
        assertThat(page.getByTestId("study-question").first()).hasText("K3");
    }

    @Test
    void studyKeysAreIgnoredWhileButtonIsFocused() {
        Page page = newPage();
        registerAndLogin(page, "focusstudy", "Fokusas");
        createSet(page, "Fokusas");
        addCard(page, "F1", "A1", 1);
        addCard(page, "F2", "A2", 2);

        page.getByTestId("study").click();
        assertThat(page.getByTestId("study-pos")).hasText("1");

        // Space ant mygtuko: naršyklė paspaudžia mygtuką vieną kartą – kortelė apverčiama tik kartą
        page.getByTestId("study-flip").focus();
        page.keyboard().press("Space");
        assertThat(page.getByTestId("study-card")).hasClass(FLIPPED);
        page.waitForTimeout(700);
        assertThat(page.getByTestId("study-card")).hasClass(FLIPPED);
    }

    @Test
    void arrowKeysDoNotNavigateWhileButtonIsFocused() {
        Page page = newPage();
        registerAndLogin(page, "focusarrows", "Rodyklės");
        createSet(page, "Rodyklių fokusas");
        addCard(page, "R1", "A1", 1);
        addCard(page, "R2", "A2", 2);

        page.getByTestId("study").click();
        assertThat(page.getByTestId("study-pos")).hasText("1");
        // Specifikacija: klavišai ignoruojami, kai fokusas ant mygtuko
        page.getByTestId("study-flip").focus();
        page.keyboard().press("ArrowRight");
        page.waitForTimeout(300);
        assertThat(page.getByTestId("study-pos")).hasText("1");
    }

    // ----- Konspektas → kortelė -----

    @Test
    void emptyNoteTitleDefaultsToNaujasKonspektas() {
        Page page = newPage();
        registerAndLogin(page, "untitled", "Be pavadinimo");
        page.navigate("/notes");
        page.getByTestId("note-create").click();

        assertThat(page.getByTestId("note-heading")).hasText("Naujas konspektas");
        waitSaved(page);
    }

    @Test
    void ctrlShiftKCreatesCardFromSelectionIntoSet() {
        Page page = newPage();
        registerAndLogin(page, "ctrlk", "Klavišininkas");
        page.navigate("/notes");
        page.getByTestId("note-title").fill("Ištraukos");
        page.getByTestId("note-create").click();
        waitSaved(page);

        page.getByTestId("note-content").click();
        page.keyboard().type("Išvestinė yra greitis.");
        waitSaved(page);

        page.getByTestId("note-content").evaluate("el => { el.focus(); el.setSelectionRange(0, 9); }");
        page.keyboard().press("Control+Shift+K");
        assertThat(page.getByTestId("card-answer")).hasValue("Išvestinė");

        page.getByTestId("card-question").fill("Kas yra išvestinė?");
        page.getByTestId("card-save").click();
        assertThat(page.getByTestId("card-result")).hasText("Kortelė sukurta.");

        page.navigate("/flashcards");
        assertThat(page.getByTestId("set-row")).hasCount(1);
        assertThat(page.getByTestId("set-row")).containsText("Ištraukos");
        page.getByTestId("set-row").locator("a").first().click();
        assertThat(page.getByTestId("card")).hasCount(1);
        assertThat(page.getByTestId("card").first()).containsText("Kas yra išvestinė?");
        assertThat(page.getByTestId("card").first()).containsText("Išvestinė");
    }

    @Test
    void saveStatusChipShowsSavedStateAfterEditing() {
        Page page = newPage();
        registerAndLogin(page, "chip", "Chip");
        page.navigate("/notes");
        page.getByTestId("note-create").click();
        waitSaved(page);

        page.getByTestId("note-content").click();
        page.keyboard().type("Tekstas");
        waitSaved(page);
        assertThat(page.getByTestId("save-status")).hasText("Visi pakeitimai išsaugoti");
    }
}
