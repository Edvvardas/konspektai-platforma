package lt.vgtu.konspektai.flashcards.controller;

import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.flashcards.dto.CardRequest;
import lt.vgtu.konspektai.flashcards.dto.CreateRequest;
import lt.vgtu.konspektai.flashcards.dto.FlashcardDtoMapper;
import lt.vgtu.konspektai.flashcards.dto.IdResponse;
import lt.vgtu.konspektai.flashcards.dto.PublishRequest;
import lt.vgtu.konspektai.flashcards.dto.QuickCardRequest;
import lt.vgtu.konspektai.flashcards.dto.QuickCardResponse;
import lt.vgtu.konspektai.flashcards.dto.SetResponse;
import lt.vgtu.konspektai.flashcards.dto.SetRowResponse;
import lt.vgtu.konspektai.flashcards.service.FlashcardService;
import lt.vgtu.konspektai.shared.UserPrincipal;
import lt.vgtu.konspektai.shared.dto.MessageResponse;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Kortelių rinkiniai, kortelių kūrimas (taip pat iš konspekto fragmento), kartojimas ir paskelbimas (PA11). */
@RestController
@RequestMapping("/api/flashcards")
@RequiredArgsConstructor
public class FlashcardApiController {

    private final FlashcardService service;
    private final FlashcardDtoMapper mapper;

    @GetMapping
    public List<SetRowResponse> list(@AuthenticationPrincipal UserPrincipal me) {
        return mapper.toResponses(service.mySets(me.id()));
    }

    @PostMapping
    public IdResponse create(@AuthenticationPrincipal UserPrincipal me, @RequestBody CreateRequest body) {
        return new IdResponse(service.createSet(me.id(), nz(body.title()), body.sourceNoteId()));
    }

    @GetMapping("/{id}")
    public SetResponse edit(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id) {
        return mapper.toResponse(service.forEditing(id, me.id()));
    }

    @GetMapping("/{id}/study")
    public SetResponse study(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id) {
        return mapper.toResponse(service.forStudy(id, me));
    }

    @PostMapping("/{id}/cards")
    public MessageResponse addCard(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                   @RequestBody CardRequest body) {
        service.addCard(id, me.id(), nz(body.question()), nz(body.answer()));
        return new MessageResponse("Kortelė pridėta.");
    }

    @PutMapping("/{id}/cards/{cardId}")
    public MessageResponse editCard(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                    @PathVariable UUID cardId, @RequestBody CardRequest body) {
        service.updateCard(id, cardId, me.id(), nz(body.question()), nz(body.answer()));
        return new MessageResponse("Kortelė atnaujinta.");
    }

    @DeleteMapping("/{id}/cards/{cardId}")
    public MessageResponse deleteCard(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                      @PathVariable UUID cardId) {
        service.deleteCard(id, cardId, me.id());
        return new MessageResponse("Kortelė pašalinta.");
    }

    @PostMapping("/{id}/publish")
    public MessageResponse publish(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id,
                                   @RequestBody PublishRequest body) {
        service.publish(id, me.id(), mapper.toMetadata(body));
        return new MessageResponse("Kortelių rinkinys paskelbtas.");
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@AuthenticationPrincipal UserPrincipal me, @PathVariable UUID id) {
        service.delete(id, me);
        return new MessageResponse("Rinkinys ištrintas.");
    }

    /** Kortelė iš pažymėto konspekto fragmento: į esamą arba naują rinkinį. */
    @PostMapping("/cards")
    public QuickCardResponse cardFromNote(@AuthenticationPrincipal UserPrincipal me, @RequestBody QuickCardRequest body) {
        UUID setId = service.addQuickCard(me.id(), mapper.toDomain(body));
        return new QuickCardResponse(true, setId.toString());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
