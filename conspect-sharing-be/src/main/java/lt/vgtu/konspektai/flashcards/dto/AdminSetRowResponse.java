package lt.vgtu.konspektai.flashcards.dto;

import java.util.UUID;

public record AdminSetRowResponse(UUID id, String title, String status, String statusLabel, long cardCount,
                                  String authorName) {
}
