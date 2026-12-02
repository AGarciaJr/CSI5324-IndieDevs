/* The api for creating and retrieving messages, organized into conversations between two users
 */

package com.indiedev.backend.controller;

import com.indiedev.backend.dto.RecipientDTO;
import com.indiedev.backend.dto.SendMessageRequest;
import com.indiedev.backend.model.Conversation;
import com.indiedev.backend.model.Message;
import com.indiedev.backend.model.MessageWrapper;
import com.indiedev.backend.model.Role;
import com.indiedev.backend.model.UserAccount;
import com.indiedev.backend.model.UserWrapper;
import com.indiedev.backend.service.ConversationService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;
    private final com.indiedev.backend.service.AccessControlService accessControlService;

    public ConversationController(
            ConversationService conversationService,
            com.indiedev.backend.service.AccessControlService accessControlService) {
        this.conversationService = conversationService;
        this.accessControlService = accessControlService;
    }

    // Send a message to an artist or fan by account name or ID (creates conversation if not existing)
    @PostMapping("/send")
    public Message sendMessage(
            @RequestBody SendMessageRequest request,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        // The sender is the signed-in account, whatever the request body says
        return conversationService.sendMessage(member(callerId), request);
    }

    private UserAccount member(Long callerId) {
        return accessControlService.requireAnyRole(callerId, Role.FAN, Role.ARTIST, Role.ADMIN);
    }

    private void requireParticipant(Long callerId, Long conversationId) {
        UserAccount caller = member(callerId);
        Conversation conversation = conversationService.getConversationById(conversationId);
        if (conversation == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found");
        }
        if (!caller.getId().equals(conversation.getUser1Id())
                && !caller.getId().equals(conversation.getUser2Id())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You are not part of this conversation");
        }
    }

    // Get all conversations for a specific user (Fan or Artist)
    @GetMapping("/user/{userId}")
    public List<Conversation> getConversationsForUser(
            @PathVariable Long userId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        if (!member(callerId).getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only view your conversations");
        }
        return conversationService.getConversationsForUser(userId);
    }

    // Get all messages in a specific conversation
    @GetMapping("/{conversationId}/messages")
    public List<Message> getMessagesForConversation(
            @PathVariable Long conversationId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        requireParticipant(callerId, conversationId);
        return conversationService.getMessagesForConversation(conversationId);
    }

    // Search potential recipients by name, handle, or genre
    @GetMapping("/recipients")
    public List<RecipientDTO> searchRecipients(@RequestParam(required = false, defaultValue = "") String query) {
        return conversationService.searchRecipients(query);
    }

    // Begin a new conversation between two users (admins only: the users come from the request body)
    @PostMapping
    public Conversation saveConversation(
            @RequestBody UserWrapper userWrapper,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        accessControlService.requireRole(callerId, Role.ADMIN);
        return conversationService.saveConversation(userWrapper);
    }

    // Add a message by a given user to an ongoing conversation (admins only; members use /send)
    @PostMapping(path = "/messages")
    public Message saveMessage(
            @RequestBody MessageWrapper messageWrapper,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        accessControlService.requireRole(callerId, Role.ADMIN);
        return conversationService.saveMessage(messageWrapper);
    }

    // Get all stored conversations (admins only)
    @GetMapping
    public List<Conversation> getAllConversations(
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        accessControlService.requireRole(callerId, Role.ADMIN);
        return conversationService.getAllConversations();
    }

    // Get a conversation object (containing a list of messages) corresponding to a given conversation id
    @GetMapping(path = "/byconversationid/{conversationId}")
    public Conversation getConversation(
            @PathVariable Long conversationId,
            @RequestHeader(value = "X-User-Id", required = false) Long callerId) {
        requireParticipant(callerId, conversationId);
        return conversationService.getConversationById(conversationId);
    }
}
