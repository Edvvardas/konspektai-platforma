package lt.vgtu.konspektai.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Kalendoriaus pop-over: kūrimas paspaudus dieną, įvykio peržiūra ir šalinimas, mėnesio navigacija klaviatūra,
 * „Naujas“ ir „Šiandien“ mygtukai bei sąsajos kūrimo forma šone.
 */
class CalendarQuickCreateE2eTest extends E2eSupport {

    private static final ZoneId VILNIUS = ZoneId.of("Europe/Vilnius");
    private static final String MONTH = "2027-03";
    private static final String GROUP = "PRIf-23/1";

    @Autowired
    Clock clock;

    private static String cell(String isoDate) {
        return "[aria-label='Sukurti atsiskaitymą: " + isoDate + "']";
    }

    private void openCalendar(Page page, String month) {
        page.navigate("/calendar?month=" + month);
        assertThat(page.getByTestId("month-label")).isVisible();
    }

    /** Paspaudžia dienos langelio viršutinį kairįjį kampą (kad nepataikytų į įvykį langelyje). */
    private void clickDay(Page page, String isoDate) {
        page.locator(cell(isoDate)).click(new Locator.ClickOptions().setPosition(4, 4));
    }

    private void joinGroup(Page page, String group) {
        page.navigate("/groups");
        page.locator("tr[data-group='" + group + "'] [data-testid=group-join]").click();
        assertThat(page.getByTestId("flash-success")).hasText("Prisijungėte prie grupės.");
    }

    private void quickCreate(Page page, String title, String time, boolean withEnter) {
        page.getByTestId("qc-title").fill(title);
        page.getByTestId("qc-time").fill(time);
        page.getByTestId("qc-subject").selectOption(new SelectOption().setLabel(SUBJECT));
        if (withEnter) {
            page.getByTestId("qc-title").press("Enter");
        } else {
            page.getByTestId("qc-save").click();
        }
    }

    @Test
    void clickingEmptyDayOpensPopoverForThatDate() {
        Page page = newPage();
        registerAndLogin(page, "qcopen", "Kalendorius");
        openCalendar(page, MONTH);

        clickDay(page, "2027-03-10");
        assertThat(page.getByTestId("qc-form")).isVisible();
        assertThat(page.getByTestId("qc-form")).containsText("Naujas atsiskaitymas · 2027-03-10");
        assertThat(page.getByTestId("qc-title")).isFocused();
    }

    @Test
    void personalAssessmentCreatedWithEnterAppearsOnSameDay() {
        Page page = newPage();
        registerAndLogin(page, "qcenter", "Enter Kūrėjas");
        openCalendar(page, MONTH);

        String title = "Kontrolinis " + System.nanoTime();
        clickDay(page, "2027-03-10");
        quickCreate(page, title, "09:00", true);

        assertThat(page.getByTestId("flash-success")).containsText("Atsiskaitymas");
        assertThat(page.getByTestId("qc-form")).hasCount(0);
        // Įvykis turi atsirasti būtent tą pačią dieną (ne ±1 dieną dėl laiko juostos)
        assertThat(page.locator(cell("2027-03-10")).getByTestId("calendar-event").filter(
                new Locator.FilterOptions().setHasText(title))).hasCount(1);
        assertThat(page.locator(cell("2027-03-09")).getByTestId("calendar-event").filter(
                new Locator.FilterOptions().setHasText(title))).hasCount(0);
        assertThat(page.locator(cell("2027-03-11")).getByTestId("calendar-event").filter(
                new Locator.FilterOptions().setHasText(title))).hasCount(0);
    }

    @Test
    void midnightAssessmentStaysOnSelectedDay() {
        // Vidurnaktis Vilniuje: jei laikas paverčiamas per UTC, įvykis nukeliautų į ankstesnę dieną.
        Page page = newPage();
        registerAndLogin(page, "qcmidnight", "Vidurnaktis");
        openCalendar(page, MONTH);

        String title = "Vidurnakčio egzaminas " + System.nanoTime();
        clickDay(page, "2027-03-10");
        quickCreate(page, title, "00:30", false);
        assertThat(page.getByTestId("flash-success")).containsText("Atsiskaitymas");

        Locator entry = page.locator(cell("2027-03-10")).getByTestId("calendar-event")
                .filter(new Locator.FilterOptions().setHasText(title));
        assertThat(entry).hasCount(1);
        entry.click();
        assertThat(page.getByTestId("entry-popover")).containsText("2027-03-10 00:30");
    }

    @Test
    void dstGapDayEntryStaysOnThatDay() {
        // 2027-03-28 Vilniuje pereinama į vasarinį laiką (03:00 → 04:00); įvykis turi likti tą pačią dieną.
        Page page = newPage();
        registerAndLogin(page, "qcdst", "Laiko Juosta");
        openCalendar(page, MONTH);

        String title = "DST diena " + System.nanoTime();
        clickDay(page, "2027-03-28");
        quickCreate(page, title, "03:30", false);
        assertThat(page.getByTestId("flash-success")).containsText("Atsiskaitymas");
        assertThat(page.locator(cell("2027-03-28")).getByTestId("calendar-event").filter(
                new Locator.FilterOptions().setHasText(title))).hasCount(1);
    }

    @Test
    void escClosesPopoverWithoutSaving() {
        Page page = newPage();
        registerAndLogin(page, "qcesc", "Escape");
        openCalendar(page, MONTH);

        String title = "Neišsaugotas " + System.nanoTime();
        clickDay(page, "2027-03-12");
        page.getByTestId("qc-title").fill(title);
        page.keyboard().press("Escape");

        assertThat(page.getByTestId("qc-form")).hasCount(0);
        assertThat(page.getByTestId("calendar-event").filter(new Locator.FilterOptions().setHasText(title))).hasCount(0);
        page.navigate("/calendar?month=" + MONTH);
        assertThat(page.getByTestId("calendar-event").filter(new Locator.FilterOptions().setHasText(title))).hasCount(0);
    }

    @Test
    void saveIsDisabledUntilRequiredFieldsAreFilled() {
        Page page = newPage();
        registerAndLogin(page, "qcrequired", "Privalomi");
        openCalendar(page, MONTH);
        clickDay(page, "2027-03-05");

        assertThat(page.getByTestId("qc-save")).isDisabled();
        page.getByTestId("qc-title").fill("Tik pavadinimas");
        assertThat(page.getByTestId("qc-save")).isDisabled(); // dalykas dar nepasirinktas
        page.getByTestId("qc-subject").selectOption(new SelectOption().setLabel(SUBJECT));
        assertThat(page.getByTestId("qc-save")).isEnabled();
        page.getByTestId("qc-title").fill("   ");
        assertThat(page.getByTestId("qc-save")).isDisabled(); // tik tarpai neturi būti pavadinimas
        page.getByTestId("qc-time").fill("");
        page.getByTestId("qc-title").fill("Pavadinimas");
        assertThat(page.getByTestId("qc-save")).isDisabled(); // tuščias laikas
    }

    @Test
    void groupOptionDisabledWithoutGroupsAndWorksAfterJoining() {
        Page alice = newPage();
        registerAndLogin(alice, "qcgrpa", "Grupės Autorė");
        openCalendar(alice, MONTH);
        clickDay(alice, "2027-03-15");
        assertThat(alice.getByTestId("qc-group")).isDisabled();

        Page bob = newPage();
        registerAndLogin(bob, "qcgrpb", "Grupės Narys");
        joinGroup(alice, GROUP);
        joinGroup(bob, GROUP);

        openCalendar(alice, MONTH);
        clickDay(alice, "2027-03-15");
        assertThat(alice.getByTestId("qc-group")).isEnabled();
        alice.getByTestId("qc-group").click();
        alice.getByTestId("qc-group-id").selectOption(new SelectOption().setLabel(GROUP));

        String title = "Grupės kontrolinis " + System.nanoTime();
        quickCreate(alice, title, "12:00", false);
        assertThat(alice.getByTestId("flash-success")).containsText("Atsiskaitymas");

        bob.navigate("/calendar?month=" + MONTH);
        assertThat(bob.locator(cell("2027-03-15")).getByTestId("calendar-event").filter(
                new Locator.FilterOptions().setHasText(title))).hasCount(1);
    }

    @Test
    void clickingEntryOpensDetailsAndDeleteRemovesIt() {
        Page page = newPage();
        registerAndLogin(page, "qcdetail", "Detalės");
        openCalendar(page, MONTH);
        String title = "Šalinamas " + System.nanoTime();
        clickDay(page, "2027-03-20");
        quickCreate(page, title, "10:00", true);
        assertThat(page.getByTestId("flash-success")).containsText("Atsiskaitymas");

        Locator entry = page.getByTestId("calendar-event").filter(new Locator.FilterOptions().setHasText(title));
        entry.click();
        assertThat(page.getByTestId("entry-popover")).containsText(title);
        assertThat(page.getByTestId("entry-popover")).containsText("Asmeninis");
        assertThat(page.getByTestId("entry-open")).hasAttribute("href", Pattern.compile("/calendar/.+"));

        page.getByTestId("entry-delete").click();
        confirm(page);
        assertThat(page.getByTestId("entry-popover")).hasCount(0);
        assertThat(page.getByTestId("calendar-event").filter(new Locator.FilterOptions().setHasText(title))).hasCount(0);
        page.navigate("/calendar?month=" + MONTH);
        assertThat(page.getByTestId("calendar-event").filter(new Locator.FilterOptions().setHasText(title))).hasCount(0);
    }

    @Test
    void arrowKeysChangeMonthOnlyWhenNoInputFocused() {
        Page page = newPage();
        registerAndLogin(page, "qcarrows", "Rodyklės");
        openCalendar(page, MONTH);

        page.locator("body").click(new Locator.ClickOptions().setPosition(1, 1));
        page.keyboard().press("ArrowRight");
        assertThat(page).hasURL(Pattern.compile(".*month=2027-04$"));
        assertThat(page.getByTestId("month-label")).isVisible();
        page.keyboard().press("ArrowLeft");
        assertThat(page).hasURL(Pattern.compile(".*month=2027-03$"));
    }

    /** Kiekvienas paspaudimas, atliktas po to, kai mėnuo jau užkrautas, perkelia tiksliai vienu mėnesiu. */
    @Test
    void arrowKeyAfterMonthLoadedMovesExactlyOneMonth() {
        Page page = newPage();
        registerAndLogin(page, "qcarrowstep", "Žingsnis");
        openCalendar(page, MONTH);
        page.locator("body").click(new Locator.ClickOptions().setPosition(1, 1));

        page.keyboard().press("ArrowRight");
        assertThat(page).hasURL(Pattern.compile(".*month=2027-04$"));
        assertThat(page.getByTestId("month-label")).isVisible();
        page.keyboard().press("ArrowRight");
        assertThat(page).hasURL(Pattern.compile(".*month=2027-05$"));
    }

    /** Du greiti paspaudimai iš eilės turi pastumti kalendorių du mėnesius (nepraradžiant antrojo). */
    @Test
    void rapidDoubleArrowPressMovesTwoMonths() {
        Page page = newPage();
        registerAndLogin(page, "qcarrowfast", "Greitai");
        openCalendar(page, MONTH);
        page.locator("body").click(new Locator.ClickOptions().setPosition(1, 1));

        page.keyboard().press("ArrowRight");
        page.keyboard().press("ArrowRight");
        assertThat(page).hasURL(Pattern.compile(".*month=2027-05$"));
    }

    @Test
    void typingInPopoverDoesNotChangeMonth() {
        Page page = newPage();
        registerAndLogin(page, "qcnoarrow", "Be Rodyklių");
        openCalendar(page, MONTH);

        clickDay(page, "2027-03-18");
        page.getByTestId("qc-title").click();
        page.keyboard().press("ArrowRight");
        page.keyboard().press("ArrowLeft");
        page.keyboard().press("ArrowLeft");
        page.getByTestId("qc-title").pressSequentially("abc");
        assertThat(page.getByTestId("qc-form")).isVisible();
        assertThat(page).hasURL(Pattern.compile(".*month=2027-03$"));
        assertThat(page.getByTestId("qc-title")).hasValue("abc");
    }

    @Test
    void newButtonOpensPopoverForTodayWhenCurrentMonthShown() {
        Page page = newPage();
        registerAndLogin(page, "qcnaujas", "Naujas Mygtukas");
        page.navigate("/calendar");
        LocalDate today = LocalDate.now(clock.withZone(VILNIUS));

        page.getByTestId("add-assessment").click();
        assertThat(page.getByTestId("qc-form")).containsText("Naujas atsiskaitymas · " + today);
    }

    @Test
    void newButtonOnOtherMonthUsesFirstDayOfMonth() {
        Page page = newPage();
        registerAndLogin(page, "qcnaujas2", "Naujas Kitas");
        openCalendar(page, MONTH);

        page.getByTestId("add-assessment").click();
        assertThat(page.getByTestId("qc-form")).containsText("Naujas atsiskaitymas · 2027-03-01");
    }

    @Test
    void todayButtonReturnsToCurrentMonth() {
        Page page = newPage();
        registerAndLogin(page, "qcsiandien", "Šiandien");
        openCalendar(page, MONTH);
        String shownLabel = page.getByTestId("month-label").innerText();

        page.getByTestId("today-button").click();
        assertThat(page).hasURL(Pattern.compile(".*/calendar$"));
        assertThat(page.getByTestId("month-label")).not().hasText(shownLabel);
    }

    @Test
    void sidebarCreateFormStillWorks() {
        Page page = newPage();
        registerAndLogin(page, "qcsidebar", "Šoninė Forma");
        page.navigate("/calendar");
        String title = "Šoninis " + System.nanoTime();
        page.getByTestId("as-title").fill(title);
        page.getByTestId("as-subject").selectOption(new SelectOption().setLabel(SUBJECT));
        page.getByTestId("as-due").fill("2027-03-22T14:00");
        page.getByTestId("as-submit").click();

        assertThat(page.getByTestId("flash-success")).hasText("Atsiskaitymas išsaugotas.");
        openCalendar(page, MONTH);
        assertThat(page.locator(cell("2027-03-22")).getByTestId("calendar-event").filter(
                new Locator.FilterOptions().setHasText(title))).hasCount(1);
    }
}
