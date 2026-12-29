package me.noynto.eosa.event;

import java.time.Instant;

import me.noynto.eosa.shared.ImageId;
import me.noynto.eosa.shared.CollaboratorId;

public class Collaborator {
    private CollaboratorId id;
    private String name;
    private String description;
    private String address;
    private String postalCode;
    private String city;
    private String linkUrl;
    private ImageId imageId;
    private int defaultCapacity;
    private int defaultDurationMinutes;
    private boolean archived;
    private Integer defaultBookingAmountCents;

    private String stripeAccountId;

    private String contactName;
    private String contactEmail;
    private String contactPhone;
    private String stripeSignupToken;
    private Instant stripeSignupExpiresAt;

    public Collaborator() {
    }

    public Integer getDefaultBookingAmountCents() {
        return defaultBookingAmountCents;
    }

    public void setDefaultBookingAmountCents(Integer defaultBookingAmountCents) {
        this.defaultBookingAmountCents = defaultBookingAmountCents;
    }

    /** Compte Stripe Connect qui reçoit la part de l'activité ; null tant qu'il n'est pas saisi. */
    public String getStripeAccountId() {
        return stripeAccountId;
    }

    public void setStripeAccountId(String stripeAccountId) {
        this.stripeAccountId = stripeAccountId;
    }

    public CollaboratorId getId() {
        return id;
    }

    public void setId(CollaboratorId id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getLinkUrl() {
        return linkUrl;
    }

    public void setLinkUrl(String linkUrl) {
        this.linkUrl = linkUrl;
    }

    public ImageId getImageId() {
        return imageId;
    }

    public void setImageId(ImageId imageId) {
        this.imageId = imageId;
    }

    public int getDefaultCapacity() {
        return defaultCapacity;
    }

    public void setDefaultCapacity(int defaultCapacity) {
        this.defaultCapacity = defaultCapacity;
    }

    public int getDefaultDurationMinutes() {
        return defaultDurationMinutes;
    }

    public void setDefaultDurationMinutes(int defaultDurationMinutes) {
        this.defaultDurationMinutes = defaultDurationMinutes;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public String getContactName() {
        return contactName;
    }

    public void setContactName(String contactName) {
        this.contactName = contactName;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public void setContactEmail(String contactEmail) {
        this.contactEmail = contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    /** Jeton du lien d'inscription chez Stripe ; null tant qu'aucun lien n'a été créé. */
    public String getStripeSignupToken() {
        return stripeSignupToken;
    }

    public void setStripeSignupToken(String stripeSignupToken) {
        this.stripeSignupToken = stripeSignupToken;
    }

    public Instant getStripeSignupExpiresAt() {
        return stripeSignupExpiresAt;
    }

    public void setStripeSignupExpiresAt(Instant stripeSignupExpiresAt) {
        this.stripeSignupExpiresAt = stripeSignupExpiresAt;
    }

    /** Le lien d'inscription existe et n'a pas expiré. */
    public boolean hasValidSignupLink(Instant now) {
        return stripeSignupToken != null && stripeSignupExpiresAt != null && now.isBefore(stripeSignupExpiresAt);
    }

}
