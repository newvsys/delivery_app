package com.delivery.storage.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * What an uploaded file is for. Decides the allowed file types, the size limit, the Cloudinary folder and
 * whether the file is private (KYC documents: only reachable through short-lived signed URLs) or public (images).
 */
public enum FilePurpose {

    /** Identity / licence / business documents (KYC). Private. */
    REGISTRATION_DOCUMENT("documents", true, 10 * 1024 * 1024,
            EnumSet.of(FileType.PDF, FileType.JPEG, FileType.PNG, FileType.WEBP)),

    /** Delivery person profile photo. Public. */
    PROFILE_PHOTO("profile-photos", false, 5 * 1024 * 1024,
            EnumSet.of(FileType.JPEG, FileType.PNG, FileType.WEBP)),

    /** Food vendor / business logo. Public. */
    BUSINESS_LOGO("logos", false, 5 * 1024 * 1024,
            EnumSet.of(FileType.JPEG, FileType.PNG, FileType.WEBP)),

    /** Food vendor cover image, fulfilment center / storefront photo. Public. */
    BUSINESS_IMAGE("business-images", false, 5 * 1024 * 1024,
            EnumSet.of(FileType.JPEG, FileType.PNG, FileType.WEBP)),

    /** Food vendor menu item (dish) photo. Public. */
    MENU_ITEM_IMAGE("menu-items", false, 5 * 1024 * 1024,
            EnumSet.of(FileType.JPEG, FileType.PNG, FileType.WEBP)),

    /** Grocery product / category image of a fulfilment center. Public. */
    GROCERY_IMAGE("grocery", false, 5 * 1024 * 1024,
            EnumSet.of(FileType.JPEG, FileType.PNG, FileType.WEBP)),

    /** Photo / PDF shared in a live support chat (e.g. damaged item, payment screenshot). Private. */
    CHAT_ATTACHMENT("support-chat", true, 10 * 1024 * 1024,
            EnumSet.of(FileType.PDF, FileType.JPEG, FileType.PNG, FileType.WEBP));

    private final String folder;
    private final boolean privateFile;
    private final long maxBytes;
    private final Set<FileType> allowedTypes;

    FilePurpose(String folder, boolean privateFile, long maxBytes, Set<FileType> allowedTypes) {
        this.folder = folder;
        this.privateFile = privateFile;
        this.maxBytes = maxBytes;
        this.allowedTypes = allowedTypes;
    }

    public String folder() {
        return folder;
    }

    public boolean isPrivate() {
        return privateFile;
    }

    public long maxBytes() {
        return maxBytes;
    }

    public Set<FileType> allowedTypes() {
        return allowedTypes;
    }

    public boolean isImage() {
        return this != REGISTRATION_DOCUMENT;
    }
}

