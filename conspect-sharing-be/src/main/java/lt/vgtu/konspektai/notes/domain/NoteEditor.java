package lt.vgtu.konspektai.notes.domain;

import java.util.List;

import lt.vgtu.konspektai.catalog.domain.TopicPath;
import lt.vgtu.konspektai.material.domain.MaterialSummary;

/** Konspekto redaktoriaus būsena: medžiagos įrašas, turinys, bendraautoriai ir klasifikacija. */
public record NoteEditor(MaterialSummary material, String content, long revision, boolean author, boolean editable,
                         String authorName, List<CoAuthor> coauthors, TopicPath path) {
}
