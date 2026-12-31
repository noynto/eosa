package me.noynto.eosa.jewel;

import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.JewelId;
import me.noynto.eosa.shared.VideoId;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class Jewel {
    private JewelId id;
    private String name;
    private String tagline;
    private BigDecimal price;
    private List<ImageId> imageIds = new ArrayList<>();
    private VideoId videoId;
    private JewelCategory category;
    private JewelState state;
    private Instant publishedAt;

    public Jewel() {
    }

    /** Ce qui empêche de publier le bijou, dans l'ordre où on le complète ; vide quand il peut l'être. */
    public List<Requirement> missingForPublication() {
        List<Requirement> missing = new ArrayList<>();
        if (name == null || name.isBlank()) missing.add(Requirement.NAME);
        if (category == null) missing.add(Requirement.CATEGORY);
        if (tagline == null) missing.add(Requirement.TAGLINE);
        if (price == null) missing.add(Requirement.PRICE);
        if (imageIds == null || imageIds.isEmpty()) missing.add(Requirement.IMAGE);
        return missing;
    }

    /** Ce qu'il faut à un bijou pour être publié ; le libellé complète « il lui faut ». */
    public enum Requirement {
        NAME("un nom"), CATEGORY("une catégorie"), TAGLINE("une accroche"), PRICE("un prix"), IMAGE("au moins une image");

        private final String label;

        Requirement(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /**
     * Date de la première publication, qui ordonne les nouveautés ; null tant que le bijou n'a jamais été publié.
     * Un bijou archivé puis republié garde sa date : il ne redevient pas une nouveauté.
     */
    public Instant getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(Instant publishedAt) {
        this.publishedAt = publishedAt;
    }

    public JewelId getId() {
        return id;
    }

    public void setId(JewelId id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTagline() {
        return tagline;
    }

    public void setTagline(String description) {
        this.tagline = description;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public List<ImageId> getImageIds() {
        return imageIds;
    }

    public void setImageIds(List<ImageId> imageIds) {
        this.imageIds = imageIds;
    }

    /** La vidéo du bijou, montrée avant ses images ; null quand il n'en a pas. */
    public VideoId getVideoId() {
        return videoId;
    }

    public void setVideoId(VideoId videoId) {
        this.videoId = videoId;
    }

    public JewelCategory getCategory() {
        return category;
    }

    public void setCategory(JewelCategory category) {
        this.category = category;
    }

    public JewelState getState() {
        return state;
    }

    public void setState(JewelState state) {
        this.state = state;
    }
}
