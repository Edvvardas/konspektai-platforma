package lt.vgtu.konspektai.flashcards.domain;

/** Rinkinys administratoriaus sąraše: santrauka ir autoriaus vardas. */
public record AdminFlashcardSetSummary(FlashcardSetSummary set, String authorName) {
}
