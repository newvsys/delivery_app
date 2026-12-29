package com.delivery.storage.model;

public enum StoredFileStatus {
    /** Uploaded, not yet referenced by a registration / document / profile. Deleted after the pending TTL. */
    PENDING,
    /** Referenced by a document or profile image. */
    ATTACHED,
    /** Replaced (e.g. a new logo); removed from Cloudinary by the cleanup job. */
    DISCARDED,
    /** Removed from Cloudinary. */
    DELETED
}

