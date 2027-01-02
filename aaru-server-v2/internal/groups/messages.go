package groups

import (
	"aaru-go-api/internal/aisharing"
	"aaru-go-api/internal/core"
	"aaru-go-api/internal/moderation"
	"context"
	"fmt"
	"slices"

	"github.com/google/uuid"
)

// MARK: Channels (GroupService+Channels.swift)

// CreateChannel adds a channel. A `title` channel needs the title, and takes its name when none
// is given.
func (s *Service) CreateChannel(ctx context.Context, group uuid.UUID, kind ChannelKind, name, topic *string, ref *core.MediaRef, viewer uuid.UUID) (Channel, error) {
	if err := s.requireManager(ctx, group, viewer); err != nil {
		return Channel{}, err
	}
	existing, err := s.Store.Channels(ctx, group, viewer)
	if err != nil {
		return Channel{}, err
	}
	if len(existing) >= MaxChannels {
		return Channel{}, Invalid("name", fmt.Sprintf("A group holds %d channels.", MaxChannels))
	}
	var title *core.Title
	if kind == KindTitle {
		if ref == nil {
			return Channel{}, Invalid("title", "Pick the title this channel is about.")
		}
		t, err := s.Catalog.Resolver().Resolve(ctx, *ref, nil)
		if err != nil {
			return Channel{}, err
		}
		title = &t
	}
	var raw string
	switch {
	case name != nil:
		raw = *name
	case title != nil:
		raw = core.Prefix(title.Title, MaxChannelNameLength)
	default:
		return Channel{}, Invalid("name", "Name the channel.")
	}
	clean, err := ChannelName(raw)
	if err != nil {
		return Channel{}, err
	}
	validTopic, err := ValidTopic(topic)
	if err != nil {
		return Channel{}, err
	}
	// A title channel named after its title keeps the catalog's name: that is not the member's text.
	if err := allowedChannelText(name, validTopic); err != nil {
		return Channel{}, err
	}
	position := 0
	for _, c := range existing {
		position = max(position, c.Position)
	}
	channel := Channel{
		ID: uuid.New(), GroupID: group, Kind: kind, Name: clean, Topic: validTopic, Position: position + 1,
		CreatedAt: s.now(),
	}
	if title != nil {
		id := title.ID
		channel.TitleID = &id
	}
	if err := s.Store.CreateChannel(ctx, channel); err != nil {
		return Channel{}, err
	}
	s.announce(ctx, Event{Type: EventGroupUpdated, Group: group}, group, uuid.Nil)
	return channel, nil
}

// UpdateChannel renames a channel or sets its topic; a nil field is left alone and an empty
// topic clears it.
func (s *Service) UpdateChannel(ctx context.Context, group, channel uuid.UUID, name, topic *string, viewer uuid.UUID) (Channel, error) {
	if err := s.requireManager(ctx, group, viewer); err != nil {
		return Channel{}, err
	}
	if _, err := s.requireChannel(ctx, group, channel); err != nil {
		return Channel{}, err
	}
	var newName *string
	if name != nil {
		clean, err := ChannelName(*name)
		if err != nil {
			return Channel{}, err
		}
		newName = &clean
	}
	newTopic, err := ValidTopic(topic)
	if err != nil {
		return Channel{}, err
	}
	if err := allowedChannelText(name, newTopic); err != nil {
		return Channel{}, err
	}
	if err := s.Store.UpdateChannel(ctx, channel, newName, topic != nil, newTopic); err != nil {
		return Channel{}, err
	}
	s.announce(ctx, Event{Type: EventGroupUpdated, Group: group}, group, uuid.Nil)
	return s.requireChannel(ctx, group, channel)
}

// DeleteChannel deletes a channel and its messages. The first channel stays.
func (s *Service) DeleteChannel(ctx context.Context, group, channel, viewer uuid.UUID) error {
	if err := s.requireManager(ctx, group, viewer); err != nil {
		return err
	}
	found, err := s.requireChannel(ctx, group, channel)
	if err != nil {
		return err
	}
	if found.IsDefault {
		return Invalid("channelId", "The first channel stays; rename it instead.")
	}
	if _, err := s.Store.DeleteChannel(ctx, channel); err != nil {
		return err
	}
	s.announce(ctx, Event{Type: EventGroupUpdated, Group: group}, group, uuid.Nil)
	return nil
}

// MARK: Messages (GroupService.swift)

// Page is a page of messages, the authors the viewer blocked (their messages arrive collapsed),
// and the messages that would spoil what the viewer has not watched yet (they arrive veiled).
type Page struct {
	Messages []Message
	Blocked  map[uuid.UUID]bool
	Veiled   map[uuid.UUID]bool
}

// Messages are a page of a channel's messages.
func (s *Service) Messages(ctx context.Context, group, channel uuid.UUID, cursor Cursor, limit *int, viewer uuid.UUID) (Page, error) {
	if _, err := s.Role(ctx, group, viewer); err != nil {
		return Page{}, err
	}
	found, err := s.requireChannel(ctx, group, channel)
	if err != nil {
		return Page{}, err
	}
	size := DefaultPageSize
	if limit != nil {
		size = *limit
	}
	size = min(max(size, 1), MaxPageSize)
	messages, err := s.Store.Messages(ctx, channel, cursor, size)
	if err != nil {
		return Page{}, err
	}
	blockedUsers, err := s.Social.Blocked(ctx, viewer)
	if err != nil {
		return Page{}, err
	}
	messages, err = s.HydrateComponents(ctx, messages)
	if err != nil {
		return Page{}, err
	}
	page := Page{Messages: messages, Blocked: map[uuid.UUID]bool{}, Veiled: map[uuid.UUID]bool{}}
	for _, u := range blockedUsers {
		page.Blocked[u.ID] = true
	}
	if page.Veiled, err = s.veiled(ctx, found, messages, viewer); err != nil {
		return Page{}, err
	}
	return page, nil
}

// Message is one message, and whether the viewer blocked its author.
func (s *Service) Message(ctx context.Context, group, channel, message, viewer uuid.UUID) (Message, bool, error) {
	if _, err := s.Role(ctx, group, viewer); err != nil {
		return Message{}, false, err
	}
	found, err := s.requireMessage(ctx, group, channel, message)
	if err != nil {
		return Message{}, false, err
	}
	blocked, err := s.Social.Blocked(ctx, viewer)
	if err != nil {
		return Message{}, false, err
	}
	hydrated, err := s.HydrateComponents(ctx, []Message{found})
	if err != nil {
		return Message{}, false, err
	}
	return hydrated[0], slices.ContainsFunc(blocked, func(u User) bool { return u.ID == found.AuthorID() }), nil
}

// veiled are the stamped messages that would spoil what the viewer has not watched yet. A stamp
// is about the message's own title (an `@aaru` answer from a title channel, in #ai-reply) or else
// its channel's. A stamp about no title the server knows is veiled for every reader: hidden is
// the safe side.
func (s *Service) veiled(ctx context.Context, channel Channel, messages []Message, viewer uuid.UUID) (map[uuid.UUID]bool, error) {
	veiled := map[uuid.UUID]bool{}
	progress := map[uuid.UUID]*TitleProgress{}
	for _, m := range messages {
		if m.Spoiler == nil || m.AuthorID() == viewer {
			continue
		}
		title := m.SpoilerTitleID
		if title == nil {
			title = channel.TitleID
		}
		if title == nil {
			veiled[m.ID] = true
			continue
		}
		mine, ok := progress[*title]
		if !ok {
			var err error
			if mine, err = ProgressOf(ctx, s.q(), *title, viewer); err != nil {
				return nil, err
			}
			progress[*title] = mine
		}
		if Veils(m.Spoiler, mine) {
			veiled[m.ID] = true
		}
	}
	return veiled, nil
}

// Post posts a message. A retry with the same nonce returns the first message. In a title
// channel the message carries a spoiler stamp (see SpoilerChoice).
func (s *Service) Post(ctx context.Context, group, channel uuid.UUID, body string, nonce *string, spoiler SpoilerChoice, viewer uuid.UUID) (Message, error) {
	if _, err := s.Role(ctx, group, viewer); err != nil {
		return Message{}, err
	}
	found, err := s.requireChannel(ctx, group, channel)
	if err != nil {
		return Message{}, err
	}
	author, err := s.Social.RequireHandle(ctx, viewer)
	if err != nil {
		return Message{}, err
	}
	body, err = ValidBody(body)
	if err != nil {
		return Message{}, err
	}
	if err := moderation.Check(moderation.SurfaceGroupMessage, body); err != nil {
		return Message{}, err
	}
	var key *string
	if nonce != nil {
		trimmed := trim(*nonce)
		if length(trimmed) > 64 {
			return Message{}, Invalid("clientNonce", "Keep the nonce under 64 characters.")
		}
		if trimmed != "" {
			key = &trimmed
		}
	}
	members, err := s.Store.Members(ctx, group)
	if err != nil {
		return Message{}, err
	}
	mentions, agent := Mentions(body, memberUsers(members))
	// Tagging @aaru sends the channel's recent messages to the model, so the tagger must have
	// allowed AI sharing (PRV-002). The message is refused whole, before it is saved: a posted
	// mention Aaru never answers would show the group who has not allowed.
	if agent && s.AgentAvailable {
		if err := aisharing.Require(ctx, s.q(), viewer); err != nil {
			return Message{}, err
		}
	}
	var progress map[uuid.UUID]TitleProgress
	if found.TitleID != nil {
		if progress, err = Progress(ctx, s.q(), *found.TitleID, memberIDs(members)); err != nil {
			return Message{}, err
		}
	}
	var stamp *SpoilerStamp
	if found.TitleID != nil {
		switch spoiler.Kind {
		case SpoilerStamped:
			stamp = spoiler.Stamp
		case SpoilerAuto:
			stamp = AutoStamp(progressOf(progress, viewer))
		case SpoilerFree:
		}
	}
	id := uuid.New()
	posted, err := s.Store.PostMessage(ctx, Message{
		ID: id, ChannelID: channel, Author: &author, Body: body, Mentions: mentions, MentionsAgent: agent,
		CreatedAt: s.now(), Spoiler: stamp,
	}, key)
	if err != nil {
		return Message{}, err
	}
	blockedBy, err := s.Social.Blockers(ctx, viewer)
	if err != nil {
		return Message{}, err
	}
	s.publish(ctx, Event{
		Type: EventMessageCreated, Group: group, Channel: channel, MessageID: posted.ID, Message: &posted,
		BlockedBy: blockedBy, VeiledFor: VeiledFor(posted, members, progress),
	}, memberIDs(members))
	if posted.MentionsAgent {
		s.MentionAgent(ctx, posted, group, viewer)
	}
	// A retried post returns the first message, which already alerted.
	if posted.ID == id {
		s.alertMentions(ctx, posted, found, blockedBy)
	}
	return posted, nil
}

// Edit changes a message's body. Only the author edits a message.
func (s *Service) Edit(ctx context.Context, group, channel, message uuid.UUID, body string, viewer uuid.UUID) (Message, error) {
	if _, err := s.Role(ctx, group, viewer); err != nil {
		return Message{}, err
	}
	original, err := s.requireMessage(ctx, group, channel, message)
	if err != nil {
		return Message{}, err
	}
	if original.AuthorID() != viewer || original.Author == nil || original.DeletedAt != nil {
		return Message{}, Forbidden("You can only edit your own messages.")
	}
	body, err = ValidBody(body)
	if err != nil {
		return Message{}, err
	}
	if err := moderation.Check(moderation.SurfaceGroupMessage, body); err != nil {
		return Message{}, err
	}
	members, err := s.Store.Members(ctx, group)
	if err != nil {
		return Message{}, err
	}
	mentions, agent := Mentions(body, memberUsers(members))
	if err := s.Store.EditMessage(ctx, message, body, mentions, agent, s.now()); err != nil {
		return Message{}, err
	}
	edited, err := s.requireMessage(ctx, group, channel, message)
	if err != nil {
		return Message{}, err
	}
	blockedBy, err := s.Social.Blockers(ctx, viewer)
	if err != nil {
		return Message{}, err
	}
	found, err := s.requireChannel(ctx, group, channel)
	if err != nil {
		return Message{}, err
	}
	var progress map[uuid.UUID]TitleProgress
	if found.TitleID != nil {
		if progress, err = Progress(ctx, s.q(), *found.TitleID, memberIDs(members)); err != nil {
			return Message{}, err
		}
	}
	s.publish(ctx, Event{
		Type: EventMessageUpdated, Group: group, Channel: channel, MessageID: edited.ID, Message: &edited,
		BlockedBy: blockedBy, VeiledFor: VeiledFor(edited, members, progress),
	}, memberIDs(members))
	return edited, nil
}

// DeleteMessage lets the author, an admin or the owner delete a message. Deleting twice changes nothing.
func (s *Service) DeleteMessage(ctx context.Context, group, channel, message, viewer uuid.UUID) error {
	mine, err := s.Role(ctx, group, viewer)
	if err != nil {
		return err
	}
	original, err := s.requireMessage(ctx, group, channel, message)
	if err != nil {
		return err
	}
	if (original.Author == nil || original.Author.ID != viewer) && !mine.Manages() {
		return Forbidden("You can only delete your own messages.")
	}
	if err := s.Store.DeleteMessage(ctx, message, s.now()); err != nil {
		return err
	}
	s.announce(ctx, Event{Type: EventMessageDeleted, Group: group, Channel: channel, MessageID: message}, group, uuid.Nil)
	return nil
}

// MarkRead moves the viewer's read point in a channel up to a message.
func (s *Service) MarkRead(ctx context.Context, group, channel, message, viewer uuid.UUID) error {
	if _, err := s.Role(ctx, group, viewer); err != nil {
		return err
	}
	if _, err := s.requireMessage(ctx, group, channel, message); err != nil {
		return err
	}
	if err := s.Store.MarkRead(ctx, viewer, channel, message); err != nil {
		return err
	}
	s.publish(ctx, Event{Type: EventRead, Group: group, Channel: channel}, []uuid.UUID{viewer})
	return nil
}

// Typing tells the other members the viewer is typing in a channel. The socket rate-limits it.
func (s *Service) Typing(ctx context.Context, group, channel, viewer uuid.UUID) error {
	if _, err := s.Role(ctx, group, viewer); err != nil {
		return err
	}
	if _, err := s.requireChannel(ctx, group, channel); err != nil {
		return err
	}
	typist, err := s.Social.RequireHandle(ctx, viewer)
	if err != nil {
		return err
	}
	s.announce(ctx, Event{Type: EventTyping, Group: group, Channel: channel, User: &typist}, group, viewer)
	return nil
}

// HydrateComponents fills in the titles agent cards point to; a card whose title is gone is dropped.
func (s *Service) HydrateComponents(ctx context.Context, messages []Message) ([]Message, error) {
	seen := map[uuid.UUID]bool{}
	var ids []uuid.UUID
	for _, m := range messages {
		for _, c := range m.Components {
			if !seen[c.TitleID] {
				seen[c.TitleID] = true
				ids = append(ids, c.TitleID)
			}
		}
	}
	if len(ids) == 0 {
		return messages, nil
	}
	titles, err := s.titles(ctx, ids)
	if err != nil {
		return nil, err
	}
	out := make([]Message, len(messages))
	for i, m := range messages {
		var cards []Component
		for _, c := range m.Components {
			if t, ok := titles[c.TitleID]; ok {
				cards = append(cards, Component{TitleID: c.TitleID, Title: &t})
			}
		}
		m.Components = cards
		out[i] = m
	}
	return out, nil
}

// allowedChannelText runs the word filter over a channel name as the member typed it and over
// its topic (SOC-012). Nil is text that was not sent.
func allowedChannelText(name, topic *string) error {
	if name != nil {
		if err := moderation.Check(moderation.SurfaceChannelName, *name); err != nil {
			return err
		}
	}
	if topic != nil {
		return moderation.Check(moderation.SurfaceChannelTopic, *topic)
	}
	return nil
}
