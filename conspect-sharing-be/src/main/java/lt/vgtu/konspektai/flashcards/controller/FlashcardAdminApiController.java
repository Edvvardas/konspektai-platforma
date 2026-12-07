package lt.vgtu.konspektai.flashcards.controller;

import java.util.List;

import lombok.RequiredArgsConstructor;
import lt.vgtu.konspektai.flashcards.dto.AdminSetRowResponse;
import lt.vgtu.konspektai.flashcards.dto.FlashcardDtoMapper;
import lt.vgtu.konspektai.flashcards.service.FlashcardService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Visi vartotojų kortelių rinkiniai administratoriui (ADM-2). */
@RestController
@RequiredArgsConstructor
public class FlashcardAdminApiController {

    private final FlashcardService service;
    private final FlashcardDtoMapper mapper;

    @GetMapping("/api/admin/flashcards")
    public List<AdminSetRowResponse> all() {
        return mapper.toAdminResponses(service.allSets());
    }
}
