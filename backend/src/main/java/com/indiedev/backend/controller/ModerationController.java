package com.indiedev.backend.controller;

import com.indiedev.backend.model.ArtistApplication;
import com.indiedev.backend.model.BanAppeal;
import com.indiedev.backend.model.Fan;
import com.indiedev.backend.model.Artist;
import com.indiedev.backend.service.ModerationService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
@RestController
@RequestMapping("/api/moderation")
public class ModerationController {

    private final ModerationService moderationService;
    private final com.indiedev.backend.service.AccessControlService accessControlService;

    public ModerationController(
            ModerationService moderationService,
            com.indiedev.backend.service.AccessControlService accessControlService) {
        this.moderationService = moderationService;
        this.accessControlService = accessControlService;
    }

    @GetMapping("/fans")
    public List<Fan> getAllFans() {
        return moderationService.getAllFans();
    }

    @GetMapping("/fans/{id}")
    public Fan getFanById(@PathVariable Long id) {
        return moderationService.getFanById(id);
    }

    @GetMapping("/appeals")
    public List<BanAppeal> getAllAppeals() {
        return moderationService.getAllAppeals();
    }

    /**
     * Use Case: Unban Fan - Main flow step 1.
     * Retrieves open appeals. If adminId is provided, filters out appeals from bans
     * performed by this admin to prevent conflict of interest.
     */
    @GetMapping("/appeals/open")
    public List<BanAppeal> getOpenAppeals(
            @RequestParam(required = false) Long adminId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.getOpenAppealsForAdmin(callerId != null ? callerId : adminId);
    }

    /**
     * Main flow steps 2, 3, 4.
     * Retrieves details for a specific appeal (reasoning, report material, AI recommendation).
     */
    @GetMapping("/appeals/{id}")
    public BanAppeal getAppealById(
            @PathVariable Long id,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.getAppealById(id);
    }

    /**
     * Main flow steps 5, 6, 7.
     * Unbans the fan and marks the appeal approved.
     */
    @PostMapping("/appeals/{id}/unban")
    public BanAppeal unbanFan(
            @PathVariable Long id,
            @RequestParam Long adminId,
            @RequestParam(required = false) String notes,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.unbanFan(id, callerId != null ? callerId : adminId, notes);
    }

    /**
     * Extension 5a.
     * Marks the appeal as invalid and removes user's ability to submit further appeals.
     */
    @PostMapping("/appeals/{id}/invalidate")
    public BanAppeal markAppealInvalid(
            @PathVariable Long id,
            @RequestParam Long adminId,
            @RequestParam(required = false) String notes,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.markAppealInvalid(id, callerId != null ? callerId : adminId, notes);
    }

    /**
     * Use Case: Admin - Suspend artist account
     * Toggles the isSuspended flag to true for a given artist ID.
     */
    @PutMapping("/artists/{artistId}/suspend")
    public Artist suspendArtist(
            @PathVariable Long artistId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.suspendArtist(artistId);
    }

    /**
     * Use Case: Admin - Reinstate (un-suspend) artist account
     * Toggles the isSuspended flag back to false for a given artist ID.
     */
    @PutMapping("/artists/{artistId}/unsuspend")
    public Artist unsuspendArtist(
            @PathVariable Long artistId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.unsuspendArtist(artistId);
    }

    @GetMapping("/applications/pending")
    public List<ArtistApplication> getPendingApplications(
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.getPendingApplications();
    }

    @PostMapping("/applications")
    public ArtistApplication submitApplication(@RequestBody ArtistApplication app) {
        return moderationService.submitApplication(app);
    }

    @PutMapping("/applications/{applicationId}/approve")
    public ArtistApplication approveApplication(
            @PathVariable Long applicationId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.approveApplication(applicationId);
    }

    @PutMapping("/applications/{applicationId}/reject")
    public ArtistApplication rejectApplication(
            @PathVariable Long applicationId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (callerId != null) {
            accessControlService.requireRole(callerId, com.indiedev.backend.model.Role.ADMIN);
        }
        return moderationService.rejectApplication(applicationId);
    }
}
