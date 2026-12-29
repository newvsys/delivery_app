package com.delivery.storage.controller;

import com.delivery.config.OpenApiConfig;
import com.delivery.storage.dto.StoredFileResponse;
import com.delivery.storage.model.FilePurpose;
import com.delivery.storage.service.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * File uploads to Cloudinary. Upload first, then reference the returned {@code fileId} in registration, document
 * and image requests. KYC documents (REGISTRATION_DOCUMENT) are private; images are public.
 */
@RestController
@RequestMapping("/v1/uploads")
@RequiredArgsConstructor
@Tag(name = "File uploads", description = "Images and registration documents (stored in Cloudinary)")
public class FileUploadController {

    private final FileStorageService fileStorageService;

    @Operation(summary = "Upload a file for a registration in progress (no account yet)",
            description = "The phone must already be verified via /v1/phone-verification; send that verificationId as "
                    + "phoneVerificationId and use the same one in the registration request. Documents: PDF, JPEG, PNG or "
                    + "WEBP up to 10 MB; images: JPEG, PNG or WEBP up to 5 MB.")
    @PostMapping(path = "/registration", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public StoredFileResponse uploadForRegistration(@RequestPart("file") MultipartFile file,
                                                    @RequestParam FilePurpose purpose,
                                                    @RequestParam UUID phoneVerificationId) {
        return fileStorageService.uploadForRegistration(file, purpose, phoneVerificationId);
    }

    @Operation(summary = "Upload a file as the signed-in user (new documents, replacement images)",
            security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public StoredFileResponse upload(@AuthenticationPrincipal Jwt jwt,
                                     @RequestPart("file") MultipartFile file,
                                     @RequestParam FilePurpose purpose) {
        return fileStorageService.uploadForUser(file, purpose, UUID.fromString(jwt.getSubject()));
    }
}

