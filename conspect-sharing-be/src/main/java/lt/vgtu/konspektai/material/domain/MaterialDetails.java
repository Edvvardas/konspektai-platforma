package lt.vgtu.konspektai.material.domain;

import java.util.List;

import lt.vgtu.konspektai.catalog.domain.TopicPath;

/** Medžiagos peržiūra konkretaus vartotojo požiūriu (U14). */
public record MaterialDetails(Material material, StoredFile file, TopicPath path, String typeName, String authorName,
                              List<CommentView> comments, Integer myScore, ContentView content,
                              boolean mine, boolean canAdminRemove) {
}
