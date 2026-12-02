/* The service sitting between the message/conversation api and the conversation repository
 */

package com.indiedev.backend.service;

import com.indiedev.backend.dto.RecipientDTO;
import com.indiedev.backend.dto.SendMessageRequest;
import com.indiedev.backend.model.*;
import com.indiedev.backend.repository.ArtistRepository;
import com.indiedev.backend.repository.BlockedUserRepository;
import com.indiedev.backend.repository.ConversationRepository;
import com.indiedev.backend.repository.MessageRepository;
import com.indiedev.backend.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class ConversationService {

    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final UserAccountRepository userAccountRepository;
    private final ArtistRepository artistRepository;
    private final BlockedUserRepository blockedUserRepository;
    private final NotificationService notificationService;

    static final int MAX_MESSAGE = 2000;
    private static final Pattern PROHIBITED =
            Pattern.compile("(?is)<script|javascript\\s*:|\\b(?:kill yourself|i will kill you)\\b");

    public ConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            UserAccountRepository userAccountRepository,
            ArtistRepository artistRepository,
            BlockedUserRepository blockedUserRepository,
            NotificationService notificationService
    ) {
        this.blockedUserRepository = blockedUserRepository;
        this.notificationService = notificationService;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.userAccountRepository = userAccountRepository;
        this.artistRepository = artistRepository;
    }

    public Conversation getOrCreateConversation(Long u1Id, String u1Name, Long u2Id, String u2Name) {
        Optional<Conversation> existing = conversationRepository.findByUserPair(u1Id, u2Id);
        if (existing.isPresent()) {
            Conversation c = existing.get();
            if (u1Name != null && !u1Name.isBlank()) {
                if (c.getUser1Id().equals(u1Id)) c.setUser1Name(u1Name);
                else if (c.getUser2Id().equals(u1Id)) c.setUser2Name(u1Name);
            }
            if (u2Name != null && !u2Name.isBlank()) {
                if (c.getUser1Id().equals(u2Id)) c.setUser1Name(u2Name);
                else if (c.getUser2Id().equals(u2Id)) c.setUser2Name(u2Name);
            }
            return conversationRepository.save(c);
        }

        Conversation newConv = new Conversation(u1Id, u1Name, u2Id, u2Name);
        return conversationRepository.save(newConv);
    }

    public List<Conversation> getConversationsForUser(Long userId) {
        List<Conversation> list = conversationRepository.findByUserId(userId);
        for (Conversation c : list) {
            List<Message> msgs = messageRepository.findByConversationIdOrderByTimestampAsc(c.getId());
            c.setMessages(msgs);
        }
        return list;
    }

    public List<Message> getMessagesForConversation(Long conversationId) {
        return messageRepository.findByConversationIdOrderByTimestampAsc(conversationId);
    }

    // Recipient ids are always account ids. An artist can also be found by profile name.
    @Transactional
    public Message sendMessage(UserAccount sender, SendMessageRequest req) {
        // Extension 4a: empty message
        if (req.getMessageText() == null || req.getMessageText().trim().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Message text cannot be empty.");
        }
        String text = req.getMessageText().trim();
        if (text.length() > MAX_MESSAGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Messages can be at most " + MAX_MESSAGE + " characters.");
        }
        // Extension 4b: message not allowable
        if (PROHIBITED.matcher(text).find()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This message breaks the community rules (no script links or threats). Please change it and try again.");
        }

        UserAccount recipient = findRecipient(req)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No account matches that recipient."));
        if (recipient.getId().equals(sender.getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot message yourself.");
        }
        if (!recipient.isActive() || blocks(recipient, sender)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not accepting your messages.");
        }

        Long senderId = sender.getId();
        String senderName = nameOf(sender);
        Long recipientId = recipient.getId();
        String recipientName = nameOf(recipient);

        Conversation conversation = getOrCreateConversation(senderId, senderName, recipientId, recipientName);

        Message message = new Message(
                conversation.getId(),
                senderId,
                senderName,
                recipientId,
                recipientName,
                req.getMessageText().trim()
        );
        message.setTimestamp(LocalDateTime.now());
        Message saved = messageRepository.save(message);

        conversation.setLastMessageText(saved.getMessageText());
        conversation.setLastMessageAt(saved.getTimestamp());
        conversationRepository.save(conversation);

        // Special requirement: the recipient is told they have a new message
        notificationService.notify(recipientId, "New message from "
                + (senderName.length() > 200 ? senderName.substring(0, 200) : senderName));
        return saved;
    }

    private Optional<UserAccount> findRecipient(SendMessageRequest req) {
        if (req.getRecipientId() != null) {
            return userAccountRepository.findById(req.getRecipientId());
        }
        if (req.getRecipientName() == null || req.getRecipientName().isBlank()) {
            return Optional.empty();
        }
        String name = req.getRecipientName().trim();
        Optional<UserAccount> byAccount = userAccountRepository.findByUsernameIgnoreCase(name);
        if (byAccount.isPresent()) {
            return byAccount;
        }
        List<UserAccount> byName = userAccountRepository
                .findByDisplayNameContainingIgnoreCaseOrUsernameContainingIgnoreCase(name, name).stream()
                .filter(a -> name.equalsIgnoreCase(a.getDisplayName())).toList();
        if (byName.size() > 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "More than one account has that name. Pick the recipient from the list.");
        }
        if (!byName.isEmpty()) {
            return Optional.of(byName.get(0));
        }
        return artistRepository.search(name, null, null).stream()
                .filter(a -> name.equalsIgnoreCase(a.getName()))
                .flatMap(a -> userAccountRepository.findByArtistId(a.getId()).stream())
                .findFirst();
    }

    private boolean blocks(UserAccount recipient, UserAccount sender) {
        return recipient.getArtistId() != null
                && blockedUserRepository.existsByArtistIdAndBlockedUserId(recipient.getArtistId(), sender.getId());
    }

    private String nameOf(UserAccount account) {
        return account.getDisplayName() != null ? account.getDisplayName() : account.getUsername();
    }

    public List<RecipientDTO> searchRecipients(String query) {
        List<RecipientDTO> results = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        String q = query != null ? query.trim() : "";

        // 1. Artists
        List<Artist> artists = artistRepository.search(q.isEmpty() ? null : q, null, null);
        for (Artist a : artists) {
            // Messages go to accounts, so list the artist under the account that owns the profile
            UserAccount owner = userAccountRepository.findByArtistId(a.getId()).stream().findFirst().orElse(null);
            if (owner == null || !owner.isActive()) continue;
            String key = "user-" + owner.getId();
            if (seen.add(key)) {
                String initials = Arrays.stream(a.getName().split(" "))
                        .filter(s -> !s.isEmpty())
                        .map(s -> s.substring(0, 1).toUpperCase())
                        .reduce("", (a1, b1) -> a1 + b1);
                if (initials.length() > 2) initials = initials.substring(0, 2);

                results.add(new RecipientDTO(
                        owner.getId(),
                        a.getName().toLowerCase().replaceAll("\\s+", "-"),
                        a.getName(),
                        "Artist",
                        initials.isEmpty() ? "AR" : initials,
                        a.getGenre() + " · " + (a.getLocation() != null ? a.getLocation() : "Artist")
                ));
            }
        }

        // 2. User Accounts (Fans & Creators)
        List<UserAccount> accounts = q.isEmpty()
                ? userAccountRepository.findAll()
                : userAccountRepository.findByDisplayNameContainingIgnoreCaseOrUsernameContainingIgnoreCase(q, q);

        for (UserAccount acc : accounts) {
            String key = "user-" + acc.getId();
            if (seen.add(key)) {
                String name = acc.getDisplayName() != null ? acc.getDisplayName() : acc.getUsername();
                String initials = Arrays.stream(name.split(" "))
                        .filter(s -> !s.isEmpty())
                        .map(s -> s.substring(0, 1).toUpperCase())
                        .reduce("", (a1, b1) -> a1 + b1);
                if (initials.length() > 2) initials = initials.substring(0, 2);

                results.add(new RecipientDTO(
                        acc.getId(),
                        acc.getUsername(),
                        name,
                        acc.getRole() != null ? acc.getRole().name() : "Fan",
                        initials.isEmpty() ? "FN" : initials,
                        (acc.getRole() != null ? acc.getRole().name() : "Member") + " · @" + acc.getUsername()
                ));
            }
        }

        return results;
    }

    // Backward-compatible wrappers
    public Conversation saveConversation(UserWrapper userWrapper) {
        Conversation conversation = new Conversation();
        conversation.setUser1Id(userWrapper.getUser(0).getId());
        conversation.setUser1Name(userWrapper.getUser(0).getName());
        conversation.setUser2Id(userWrapper.getUser(1).getId());
        conversation.setUser2Name(userWrapper.getUser(1).getName());
        conversation.setLastMessageAt(LocalDateTime.now());
        return conversationRepository.save(conversation);
    }

    public Message saveMessage(MessageWrapper messageWrapper) {
        Conversation conversation = getConversationByUsers(messageWrapper.getUserWrapper());
        if (conversation == null) {
            conversation = new Conversation();
            conversation.setUser1Id(messageWrapper.getUserWrapper().getUser(0).getId());
            conversation.setUser1Name(messageWrapper.getUserWrapper().getUser(0).getName());
            conversation.setUser2Id(messageWrapper.getUserWrapper().getUser(1).getId());
            conversation.setUser2Name(messageWrapper.getUserWrapper().getUser(1).getName());
            conversation = conversationRepository.save(conversation);
        }

        Message msg = messageWrapper.getMessage();
        msg.setConversationId(conversation.getId());
        if (msg.getTimestamp() == null) msg.setTimestamp(LocalDateTime.now());
        Message saved = messageRepository.save(msg);

        conversation.setLastMessageText(saved.getMessageText());
        conversation.setLastMessageAt(saved.getTimestamp());
        conversationRepository.save(conversation);

        return saved;
    }

    public List<Conversation> getAllConversations() {
        List<Conversation> list = conversationRepository.findAll();
        for (Conversation c : list) {
            c.setMessages(messageRepository.findByConversationIdOrderByTimestampAsc(c.getId()));
        }
        return list;
    }

    public Conversation getConversationById(Long conversationId) {
        Conversation c = conversationRepository.findByConversationId(conversationId);
        if (c != null) {
            c.setMessages(messageRepository.findByConversationIdOrderByTimestampAsc(conversationId));
        }
        return c;
    }

    public Conversation getConversationByUsers(UserWrapper userWrapper) {
        return conversationRepository.findByUserPair(
                userWrapper.getUser(0).getId(),
                userWrapper.getUser(1).getId()
        ).orElse(null);
    }
}
