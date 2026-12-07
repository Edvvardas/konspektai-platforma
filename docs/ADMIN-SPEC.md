# Administratoriaus pusės specifikacija (papildymas)

Remiasi KD3 aprašu: administratorius „valdo vartotojus ir kategorijas, peržiūri pranešimus apie netinkamą turinį ir,
esant pagrindui, pašalina medžiagą“. Šis papildymas išplečia administratoriaus matomumą ir greitus veiksmus.

## Tikslai

| ID | Reikalavimas |
|---|---|
| ADM-1 | **Administratorius mato viską**: bet kurią medžiagą (paskelbtą, juodraštį, pašalintą), bet kurį konspektą (peržiūra), bet kurį kortelių rinkinį, visus grupių atsiskaitymus. |
| ADM-2 | **Kortelės be grupių / be autorystės**: administratorius mato *visų* vartotojų kortelių rinkinius ir gali atidaryti kartojimui bet kurį (ir nepaskelbtą), nebūdamas jokios grupės narys. |
| ADM-3 | **Greitas medžiagos šalinimas**: administratorius gali pašalinti medžiagą tiesiai iš paieškos sąrašo ir medžiagos peržiūros puslapio – be administravimo puslapio ir be pranešimo (report). |
| ADM-4 | Kiekvienas administratoriaus šalinimas registruojamas audito žurnale (`MATERIAL_REMOVED_BY_ADMIN`). |
| ADM-5 | Studentų teisės nesikeičia. Administratorius negali *redaguoti* svetimo turinio (tik matyti ir šalinti). |

## Serveris (API)

Teisių taisyklė visur: `viewer.isAdmin()` ⇒ matomumo patikra praleidžiama. Servisai, kurie dabar priima `UUID userId`,
toliau gali priimti `UserPrincipal` arba papildomą `boolean admin`.

| Kas | Pakeitimas |
|---|---|
| `MaterialService.viewable` | `DRAFT` matomas autoriui **arba administratoriui**. |
| **Naujas** `DELETE /api/admin/materials/{id}` | `MaterialService.removeByModeration(id)` (būsena `REMOVED`, ne fizinis trynimas) + audito įrašas `MATERIAL_REMOVED_BY_ADMIN`. Atsakymas `{"message":"Medžiaga pašalinta."}`. Saugoma `/api/admin/**` (tik ADMIN). |
| **Naujas** `GET /api/admin/flashcards` | Visų vartotojų rinkiniai (išskyrus `REMOVED`), tas pats formatas kaip `GET /api/flashcards` + `authorName`. |
| `FlashcardService.forStudy` | Administratorius atidaro bet kurį rinkinį (ir nepaskelbtą). |
| `DELETE /api/flashcards/{id}` | Administratorius gali pašalinti bet kurį rinkinį. |
| `NoteService.previewHtml` | Administratorius gali peržiūrėti bet kurį konspektą (tik skaityti; redagavimas – ne). |
| `AssessmentService.canView` | Administratorius mato visus grupių atsiskaitymus; kalendoriuje – visų grupių įrašai. |
| `MaterialDetailResponse` | Pridedamas laukas `canAdminRemove: boolean` (true, kai žiūri administratorius ir būsena ≠ `REMOVED`). |

## Sąsaja

| Vieta | Pakeitimas |
|---|---|
| `pages/materials/Search.tsx` | Kai `me.admin`, kiekvienoje eilutėje – ikonėlė „Pašalinti“ (raudona, `data-testid="admin-remove-material"`). Paspaudus – esamas patvirtinimo dialogas (`confirm.tsx`), tada `DELETE /api/admin/materials/{id}`, flash pranešimas, eilutė dingsta iš sąrašo. |
| `pages/materials/Detail.tsx` | Kai `canAdminRemove` – mygtukas „Pašalinti (administratorius)“ antraštėje; po šalinimo grįžtama į `/materials`. |
| `pages/flashcards/SetsList.tsx` | Kai `me.admin` – papildoma skiltis/skirtukas „Visi rinkiniai“ iš `GET /api/admin/flashcards`, su autoriumi, nuoroda į kartojimą ir šalinimo ikonėle. |

## Priėmimo kriterijai

1. Admin, nebūdamas jokios grupės narys, `GET /api/admin/flashcards` mato studentų rinkinius ir atidaro `/api/flashcards/{id}/study` nepaskelbtam rinkiniui (200).
2. Studentas tam pačiam nepaskelbtam rinkiniui gauna 404 (nepasikeitė).
3. Admin paieškos sąraše paspaudžia šalinimo ikonėlę → patvirtina → medžiaga dingsta iš paieškos, studentui `GET /api/materials/{id}` grąžina 404, audito žurnale yra įrašas.
4. Studentui `DELETE /api/admin/materials/{id}` grąžina 403.
5. `mvn package -DskipTests` ir `npm run build` praeina.
