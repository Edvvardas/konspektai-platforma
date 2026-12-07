package lt.vgtu.konspektai.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.FilePayload;
import com.microsoft.playwright.options.SelectOption;

import org.junit.jupiter.api.Test;

/**
 * Pagrindiniai naudotojo srautai: „Kurti“ meniu, navigacija pagal ekrano plotį, įkėlimo forma
 * (prisimenama klasifikacija, pavadinimas iš failo vardo, Ctrl+Enter), „Mano medžiaga“ šalinimas
 * ir grupių prisijungimas / išėjimas.
 */
class AppFlowsE2eTest extends E2eSupport {

    private static final String GROUP = "PRIf-23/1";

    // ----- „Kurti“ meniu ir navigacija -----

    @Test
    void createMenuItemsNavigateToTheirPages() {
        Page page = newPage();
        registerAndLogin(page, "kurti", "Kūrėjas");
        page.setViewportSize(1280, 800);
        page.navigate("/materials");

        page.getByTestId("create-menu-button").click();
        page.getByTestId("create-upload").click();
        assertThat(page).hasURL(Pattern.compile(".*/materials/new$"));

        page.getByTestId("create-menu-button").click();
        page.getByTestId("create-note").click();
        assertThat(page).hasURL(Pattern.compile(".*/notes$"));

        page.getByTestId("create-menu-button").click();
        page.getByTestId("create-flashcards").click();
        assertThat(page).hasURL(Pattern.compile(".*/flashcards$"));

        page.getByTestId("create-menu-button").click();
        page.getByTestId("create-assessment").click();
        assertThat(page).hasURL(Pattern.compile(".*/calendar$"));
    }

    @Test
    void navigationIsVisibleOnDesktopWidthsAndCollapsesOnPhone() {
        Page page = newPage();
        registerAndLogin(page, "navw", "Plotis");

        // Plačias ekranas (xl) – nuorodos su tekstu
        page.setViewportSize(1440, 900);
        page.navigate("/materials");
        assertThat(page.locator("header a[href='/groups']")).isVisible();
        assertThat(page.locator("header a[href='/groups']")).containsText("Grupės");
        assertThat(page.getByLabel("Meniu")).isHidden();

        // Vidutinis ekranas (md, 900–1199px) – nuorodos turi būti matomos (tik ikonos)
        page.setViewportSize(1000, 800);
        page.reload();
        assertThat(page.locator("header a[href='/groups']")).isVisible();
        assertThat(page.getByLabel("Meniu")).isHidden();
        assertThat(page.getByTestId("create-menu-button")).isVisible();

        // Telefonas – nuorodos paslėptos, rodomas meniu mygtukas
        page.setViewportSize(600, 800);
        page.reload();
        assertThat(page.locator("header a[href='/groups']")).isHidden();
        assertThat(page.getByLabel("Meniu")).isVisible();
    }

    // ----- Įkėlimo forma -----

    @Test
    void uploadRemembersCatalogAfterSuccessfulUpload() {
        Page page = newPage();
        registerAndLogin(page, "remember", "Atmintis");
        uploadMaterial(page, "Prisimenama " + System.nanoTime(), "atmintis.txt", "tekstas");

        page.navigate("/materials/new");
        assertThat(page.locator("#universityId option:checked")).hasText(UNIVERSITY);
        assertThat(page.locator("#programId option:checked")).hasText(PROGRAM);
        assertThat(page.locator("#subjectId option:checked")).hasText(SUBJECT);
        assertThat(page.locator("#topicId option:checked")).hasText(TOPIC);
        assertThat(page.locator("#typeId option:checked")).hasText(TYPE);
    }

    @Test
    void failedUploadDoesNotRememberCatalog() {
        // Klasifikacija turi būti įsimenama tik po sėkmingo įkėlimo – nesėkmingas bandymas jos nekeičia.
        Page page = newPage();
        registerAndLogin(page, "noremember", "Nesėkmė");
        page.navigate("/materials/new");
        selectCatalog(page, SUBJECT, TOPIC, TYPE);
        page.getByTestId("upload-title").fill("Be failo");
        page.getByTestId("upload-rights").check();
        page.getByTestId("upload-submit").click();
        assertThat(page.getByTestId("flash-error")).hasText("Pasirinkite failą.");

        page.navigate("/materials/new");
        assertThat(page.locator("#subjectId")).hasValue("");
    }

    @Test
    void titleIsPrefilledFromFileNameButNotOverwritten() {
        Page page = newPage();
        registerAndLogin(page, "titlefile", "Pavadinimas");
        page.navigate("/materials/new");
        page.getByTestId("upload-file").setInputFiles(
                new FilePayload("Mano_SQL_konspektas.txt", "text/plain", "SELECT 1;".getBytes()));
        assertThat(page.getByTestId("upload-title")).hasValue("Mano SQL konspektas");

        page.navigate("/materials/new");
        page.getByTestId("upload-title").fill("Mano pavadinimas");
        page.getByTestId("upload-file").setInputFiles(
                new FilePayload("kitas.txt", "text/plain", "x".getBytes()));
        assertThat(page.getByTestId("upload-title")).hasValue("Mano pavadinimas");
    }

    @Test
    void ctrlEnterSubmitsUploadForm() {
        Page page = newPage();
        registerAndLogin(page, "ctrlenter", "Klavišai");
        page.navigate("/materials/new");
        page.getByTestId("upload-file").setInputFiles(
                new FilePayload("klavisai.txt", "text/plain", "Ctrl Enter".getBytes()));
        selectCatalog(page, SUBJECT, TOPIC, TYPE);
        page.getByTestId("upload-rights").check();
        page.getByTestId("upload-description").fill("Aprašymas");
        page.getByTestId("upload-description").press("Control+Enter");

        assertThat(page.getByTestId("flash-success")).hasText("Medžiaga paskelbta.");
    }

    // ----- Mano medžiaga -----

    @Test
    void mineInlineDeleteAsksForConfirmationAndCancelKeepsMaterial() {
        Page page = newPage();
        registerAndLogin(page, "mineinline", "Mano Medžiaga");
        String title = "Inline trynimas " + System.nanoTime();
        uploadMaterial(page, title, "trynimas.txt", "tekstas");

        page.navigate("/materials/mine");
        Locator row = page.getByTestId("my-material").filter(new Locator.FilterOptions().setHasText(title));
        assertThat(row).hasCount(1);

        row.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON, new Locator.GetByRoleOptions()
                .setName("Pašalinti: " + title)).click();
        assertThat(page.getByTestId("confirm-cancel")).isVisible();
        page.getByTestId("confirm-cancel").click();
        assertThat(page.getByTestId("my-material").filter(new Locator.FilterOptions().setHasText(title))).hasCount(1);

        row = page.getByTestId("my-material").filter(new Locator.FilterOptions().setHasText(title));
        row.getByRole(com.microsoft.playwright.options.AriaRole.BUTTON, new Locator.GetByRoleOptions()
                .setName("Pašalinti: " + title)).click();
        confirm(page);
        assertThat(page.getByTestId("flash-success")).hasText("Medžiaga pašalinta.");
        assertThat(page.getByTestId("my-material").filter(new Locator.FilterOptions().setHasText(title))).hasCount(0);
    }

    @Test
    void mineEditLinkOpensEditorForFileMaterial() {
        Page page = newPage();
        registerAndLogin(page, "mineedit", "Redaguoju");
        String title = "Redaguojama " + System.nanoTime();
        uploadMaterial(page, title, "redag.txt", "tekstas");

        page.navigate("/materials/mine");
        page.getByTestId("my-material").filter(new Locator.FilterOptions().setHasText(title))
                .getByRole(com.microsoft.playwright.options.AriaRole.LINK,
                        new Locator.GetByRoleOptions().setName("Redaguoti: " + title)).click();
        assertThat(page).hasURL(Pattern.compile(".*/materials/[^/]+/edit$"));
    }

    // ----- Grupės -----

    @Test
    void groupJoinAndLeaveUpdateStateAndPersistAfterReload() {
        Page page = newPage();
        registerAndLogin(page, "groups", "Grupių Narys");
        page.navigate("/groups");
        Locator row = page.locator("tr[data-group='" + GROUP + "']");

        row.getByTestId("group-join").click();
        assertThat(page.getByTestId("flash-success")).hasText("Prisijungėte prie grupės.");
        assertThat(row.getByTestId("group-leave")).isVisible();
        assertThat(row.getByTestId("group-join")).hasCount(0);
        assertThat(row.locator(".MuiChip-root")).hasText("Narys");

        page.reload();
        assertThat(page.locator("tr[data-group='" + GROUP + "'] [data-testid=group-leave]")).isVisible();

        page.locator("tr[data-group='" + GROUP + "'] [data-testid=group-leave]").click();
        assertThat(page.getByTestId("flash-success")).hasText("Išėjote iš grupės.");
        assertThat(page.locator("tr[data-group='" + GROUP + "'] [data-testid=group-join]")).isVisible();

        page.reload();
        assertThat(page.locator("tr[data-group='" + GROUP + "'] [data-testid=group-join]")).isVisible();
        assertThat(page.locator("tr[data-group='" + GROUP + "'] [data-testid=group-leave]")).hasCount(0);
    }

    // ----- helperiai -----
}
