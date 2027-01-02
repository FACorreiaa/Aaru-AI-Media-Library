# Privacy policy

_Last updated 2 January 2027._

Aaru is a private media library: what you watch and read, kept for you. This page says what
Aaru stores, who else sees any of it, and how to delete it. If anything here stops matching
what Aaru does, this page changes first.

## The short version

- Your library is **private**. There is no public profile and no feed, and your library is
  never shared with other users. The one thing you can make public is a list with steps, by
  making a link to it yourself (see "Shared lists"). If you choose a handle, people who know it can send you a
  friend request; friends see your handle, your name and your photo if you add one, and your
  email only if you choose to share it. Nothing else.
- **Group chats are not end-to-end encrypted.** Messages in a group are stored readable on
  Aaru's server so the group works across your devices; the apps say so in every group.
- **No ads, no tracking.** Aaru does not sell or rent data, has no advertising code, and does
  not follow you across other apps or sites. When something breaks, an error report without your
  name, email or library goes to Sentry; Aaru's server counts a few product events (below) under
  a random account id.
- **AI only with your yes.** Aaru's assistant, capture and @aaru are answered by an AI model from
  Anthropic. Aaru asks before it sends Anthropic anything of yours, says what it would send, and
  sends nothing until you allow it. You can change your answer in Settings.
- You can **delete your account** in Settings. That removes your library and account at once.

## What Aaru stores

**Your account.** How you sign in (Apple, Google or email), the identifier that service gives
Aaru, your email address when the service shares it, and your first and last name if you give
them. Your email is shown to you in your profile; nobody else sees it unless you share it (below).
Sign-in sessions are stored only as one-way hashes; on the web the session lives in a secure,
HttpOnly cookie. Email sign-in codes are stored hashed and expire after 15 minutes.
If you sign in with Apple, Aaru also keeps one token Apple issues for that sign-in, stored
encrypted. It has one use: when you delete your account, Aaru hands it back to Apple to end the
sign-in on Apple's side, so Aaru no longer appears under "Sign in with Apple" in your Apple
Account. Aaru never uses it to read anything from Apple, and it is deleted with your account.
You can sign out of your other devices from Settings: "Sign out of other devices" ends every
other sign-in of yours and keeps the one you are using. It does not remove connections (agents,
scrobblers, MyAnimeList); remove those under Settings, Connections. Deleting your account asks for a sign-in
from the last 10 minutes, so if you signed in earlier you are asked to sign in again first.

**Your library.** The titles you add, their status, whether you own them, ratings, notes,
episode progress, your lists and saved shelves, and a short history of your changes so they
can be undone.

**Tonight.** Aaru keeps which picks the Tonight strip showed you each day and whether you started
one, and your "not tonight" and "not for me" answers, so tomorrow's strip leaves them out or
weighs them down. They are built from your own library only and nobody else sees them.

**Imports.** When you import a file (IMDb, Letterboxd, Goodreads, and others), Aaru reads it and
keeps the rows it found with that import so you can review the plan before anything changes.
The uploaded file itself is not kept. From a Kindle's highlights file Aaru keeps only which books
you highlighted, never the highlights or notes. If you connect Trakt, Aaru stores Trakt's access tokens
encrypted and uses them only to import your history when you ask; disconnecting revokes them on
Trakt and deletes them here. Aaru uses Trakt but is not endorsed or certified by Trakt.

**Your listening.** If you connect a music scrobbler, Aaru keeps each track it reports you
played: the artist, track and album, its length, any ids the scrobbler sends, when you played it,
and which scrobbler and service it came from. You can also import your past listening: from
Last.fm or ListenBrainz by your username (their public listening history), or from a Spotify
extended streaming history or a YouTube Takeout watch history file. From a Spotify file Aaru
reads only the track, artist, album, when it played and for how long; it never reads the IP
address or country in it. From a YouTube file it reads only music: YouTube Music plays and
videos from an artist's own music channel. The file itself is not kept. Imported listens count
on the day you played them, in your Insights and Recap, and each import can be undone, which
deletes the listens it added. Friends never see your listens.

**MyAnimeList.** If you connect MyAnimeList, Aaru stores its access tokens encrypted. From then
on, when an anime changes in your Aaru library, Aaru sends its status, watched episodes and score
to your MyAnimeList list, one entry per season. Removing an anime from Aaru does not remove it
there. Aaru also reads your MyAnimeList anime list back: when you open Aaru (at most every 10
minutes) and every 6 hours. What you changed there since connecting comes into your Aaru library
the way an import does: it fills in what is missing and moves a status forward, never back. Once
a week Aaru reads the whole list to show, in Settings, anime you removed on MyAnimeList; Aaru keeps
them. For each entry Aaru remembers its title and what the two lists last agreed on. Disconnecting
deletes the tokens and that memory; you can also remove Aaru in MyAnimeList's account settings.

**Stremio.** If you connect Stremio, Aaru stores the link only as a one-way hash, with its name,
what it may do, and when it was last used. While it is connected, Stremio tells Aaru when you
start, pause and stop playing something, and Aaru keeps that playback session (the title,
episode, position and length) so it can tick off what you finished. Your changes from Stremio
appear in your history like any other. Revoking the link in Settings stops all of it.

**Browser extension.** If you install Aaru's extension for Chrome or Firefox and connect it, it
holds a token that can only report playback, stored in the extension and listed in Settings,
Connections, where you can revoke it. On Netflix, Disney+ and Prime Video it reads the player
page you are on: the title, season and episode shown in the player, the page address, and the
video's position and length. It sends that to Aaru when you start, pause and stop, and Aaru keeps
the playback session (the title, episode, position and length) so it can put what you start
under Watching in your library and tick off what you finished. On YouTube it reads the video's id, name and channel for Now playing (below). Apart
from Aaru's own page that hands it the token, it reads no other site, and nothing else on these
ones: no account, profile, history or other titles. It changes nothing on the page. It keeps your last few plays in the browser to show them in its
window; removing the extension deletes them. Revoking the token stops all of it.

**Now playing.** While something plays, Aaru keeps what your players report so it can show it on
Home and on your iPhone's Lock Screen: the episode or film, or the track a music scrobbler says
is playing, or the YouTube video the browser extension sees (its id, name and channel). A track
or video is kept only while it plays and deleted minutes after it stops; it is never added to
your library. One exception: a video from an artist's own music channel on YouTube (a "Topic"
channel), played past half its length or 4 minutes, is added to your listens as that artist and
track, once.

**Profile and friends.** If you choose a handle, Aaru stores it. Anyone who types your exact
handle can see it with your name and photo and send you a friend request; nobody can search or
browse for you.

**Your photo.** If you add a profile photo, your device makes a small square copy and Aaru keeps
that copy in its own database; the original stays on your device. It shows wherever your name
shows to someone signed in to Aaru: your friends, the people in your groups, Boards, and anyone
who types your exact handle. It is never shown to anyone signed out (an invite link shows only
your initials) or to someone either of you blocked. Removing it, or deleting your account,
deletes it.

**Your email.** Friends see your email only while "Friends can see my email" is on in your
profile, and it is off until you turn it on. Group members never see it. An Apple "Hide My Email"
address cannot be shared, because it takes mail only from Aaru. Aaru stores pending requests, who your friends are, who you blocked, and any report you
send about another user, a Board post or comment, or a group message (the reason and your note,
which starts with the id of the post, comment or message). You can
report a person from their profile too, and anyone, signed in or not, can report a shared list from
its page. A report from someone signed out keeps the reason, the note and the link's code, and
nothing about who sent it. The person you block or report is not
told. When a report is saved, Aaru adds one to a count for its reason and writes one log line
with the report's id and reason, never your note or anyone's account id. The developer reads
reports in the database. Deleting your account removes all of it; a report someone sent about you keeps its reason
but no longer points to you.

**Words Aaru refuses.** When you write something another person can read (a Board post or comment,
a group message, a group or channel name or topic, a note on a recommendation or a share link, a
list you make a public link to, your name or your handle), Aaru's own server checks it against a short list of words before saving it.
The text is not sent to anyone else for this, and no AI reads it for this. If it is refused,
nothing is saved and the text is not logged: Aaru adds one to a count for the kind of place
(a post, a message, a name), never the text or your account id. Your notes, the lists you
haven't shared and your chats with Aaru are not checked.

**What your friends see.** Your friends, and only your friends, see what you are watching, what
you finished and when, your ratings, the last episode you ticked, and which titles you both have.
They never see your notes. Episodes you imported or restored don't show up as activity. Turn off
"Show my library to friends" in Settings and they see only your name, handle and photo (and your
email, if you share it).

**Points, streaks and badges.** Aaru keeps a record of the points you earn (what earned them,
which title, and the day in your time zone), the days you kept a streak, and the badges you
earned. To count days in your time zone, your apps send it with each request and Aaru stores it
with those records. Your friends see your level and badges unless you turn off "Show my badges
and level to friends"; badges about your notes and the things you own are never shown to them.
The weekly friends board is off until you join it, and only friends who joined see you there.
Deleting your account removes all of it.

**Reactions and recommendations.** When you react to a friend's activity, Aaru stores which
emoji, on which of their titles and which day. When you recommend a title, Aaru stores it with
your note until your friend adds or dismisses it. Only the two of you see a recommendation;
your friend and their other friends see reactions on their rows.

**Invite links.** When you make an invite link, Aaru stores it with the title you attached (if
any), when it expires, and, once used, who opened it. Anyone holding the link sees your name,
your handle and that title, and nothing from your library. A link works once, for two weeks,
and you can revoke it. Deleting your account removes your links.

**Share links.** When you share a title, a sports match or a concert, Aaru stores the link with
what it points to and the note you wrote, if any. Anyone holding the link sees only that title,
match or concert: never your name, your handle, your note or anything from your library. Only a
signed-in friend of yours (and you) also sees that you sent it and your note; someone you blocked,
or who blocked you, never does. A link keeps working after you delete your account: deleting it
removes your name and note from every link you made and leaves only what each one points to.

**Shared lists.** You can make a public link to a list that has steps. Aaru then keeps a copy of the
list's name, its steps, the notes written in them and its titles, and anyone holding the link sees
that copy. Titles Aaru couldn't find, and titles marked adult, are not in it. They never see your statuses, your ratings, your own notes on a title, or your name; a
signed-in friend of yours also sees that you shared it, as with any share link. Changes you make to
the list later stay private until you update the link. Someone who saves the list gets their own
copy, which stays theirs. You can stop sharing at any time. That, deleting the list or deleting your
account ends the link and deletes the copy it showed.

**Limits on the website.** When you open a share or invite link, or ask for a sign-in email, on the
website, it passes your IP address to Aaru's server, so the server can limit how often one address
does that. The server counts it in memory for up to an hour and never stores it.

**Groups.** If you create or join a group, Aaru stores the group's name, its channels, who is in
it and with what role, invites waiting for an answer, and where you last read in each channel.
Every message you send in a group is stored as you wrote it, with who you tagged, and the other
members of that group can read it. Group messages are **not end-to-end encrypted**: Aaru's
server can read them. Nobody outside the group can find it or see anything in it. Deleting a
message empties it straight away. Deleting your account empties every message you sent in any
group and removes you from them; a group you owned passes to another member, or goes if nobody
else was in it. The export includes your groups and the messages you wrote.

In a channel about one title, Aaru uses your own progress in that title to hide messages that
would spoil what you have not watched yet, and to mark what you write so it is hidden from
people who are behind you. Nobody sees that mark but you. Your progress itself is shown to the
group only if you switch on "Share my progress" for that group; it is off until you do. Titles
added to a shared shelf show who added them.

**Watch parties and reading sessions.** A session shows the group who has joined. Joining means
that when the host ends the session, Aaru marks its episode, film, chapter or book in your
library, the same change as marking it yourself. The session says so before you join. You can
switch that off for yourself in any session, and you can undo the change afterwards. Nothing is
marked for a member who did not join, and nothing is marked if the session ends before its
countdown starts. Aaru shares no screen, video or sound in a session: everyone plays or reads on
their own.

**AI data sharing.** The owl's assistant, capture and @aaru in groups are answered by an AI model
from Anthropic (below). Before any of them sends Anthropic something of yours, Aaru asks you once,
"Let Aaru use AI with your data?", and lists what would be sent: what you ask Aaru, typed or
spoken, with the screen you are on and your time zone; the files, pictures and long pastes you
attach; the text and pictures you send to capture; what Aaru reads from your account to answer
(titles in your library with their status, progress and rating, your lists, stats, favorites,
listens and followed sports); and, in a group, your messages among a channel's last 30 when someone
tags @aaru. A new account is asked during the first run; an account that skipped it, or was made before
this was added, is asked when it first uses one of these. Until you answer "Allow", and after "Don't allow", Aaru sends
Anthropic nothing of yours: its server refuses the assistant, a spoken question, a chat file, a
capture of text or pictures, and a message that tags @aaru, and asks you again in place if you try
one. Skipping the question counts as not allowing. The rest of Aaru works the same either way, and a
capture of a link still works, because a link is never sent to Anthropic. Aaru stores your answer
(allowed or not) and when you gave it, with your account; it is in your export and is deleted with
your account. You can change it in Settings → Your data → AI data sharing. Turning it off stops new
sends from that moment. It does not delete the chats you already had, which stay until you delete
them (below), and it cannot take back what was already sent.

**Aaru in groups.** If you tag @aaru in a group, Aaru sends Anthropic (below) the last 30
messages of that channel, leaving out every message written by a member who has not allowed AI
data sharing, what the channel is about, and, only when it helps answer you, titles
from your own library with their status and progress. Only a member who allowed AI data sharing
can tag @aaru. Nobody in the group is shown who has or has not allowed it. It never sends another
member's library or progress. Aaru's answer is posted in the channel like any message. Aaru keeps a count of how
many questions you asked each day and how much text they used, to keep the service fair.

**Capture.** If you paste text or send pictures to Aaru to find titles in them, Aaru sends that
text or those pictures to Anthropic (below) to read the names of films, shows, anime and books, or,
if your text asks for titles, to answer with some. It is kept only until it has been read, and never
longer than an hour, then deleted. What it found becomes an import you review like any other; nothing
is added to your library until you approve it. If you ask Aaru from the owl to add several titles, the
titles it names become the same kind of import, and count as a capture. A link you send is read for the title it names and is never opened. Aaru counts how many
captures you made today and how much text each used.

**Your chats with Aaru.** When you ask Aaru something from the owl in the top bar, the
question and Aaru's answer are kept as a chat. You can read your chats again from the owl's
History and delete any one of them there or in Settings. Chats stay until you delete them, one
at a time or all at once with "Delete my chats with Aaru" in Settings. They are in your export and are removed with your account. As
with @aaru, Aaru keeps a daily count of how much text its answers used, to keep the service fair.
It also keeps a daily count of the questions you send it, with no text, to enforce the daily
limit. Both counts stay when you delete your chats and are removed with your account.

**Web search in a chat.** To answer a question about films, shows, anime, manga, books, music,
concerts, sport or art that its own data cannot (news, release dates, casts), Aaru may search the
web; a question about anything else, or about your own data, never searches. Adult sites are left
out of every search. It searches about
3 times for one question and 10 times a day. The search is run by Anthropic (below) for Aaru, and
no website learns who asked. The AI writes the search words itself from your question: Aaru tells
it to name only the topic, never you or your library, but a search about a title you asked about
names that title. The pages the answer draws on are shown under it as links, and kept
with the chat. Aaru keeps a daily count of how many searches you used, with no search words, to
enforce the limit; it stays when you delete your chats and is removed with your account.

**Files in a chat.** You can attach a file to a question, or paste a long text. Aaru's server
checks every file before anything reads it, by its contents rather than its name, and refuses
anything that is not one of the kinds it reads (pictures, PDFs, plain text, the import exports
Aaru knows, listening histories). A picture, PDF or text is sent to Anthropic (below) with your
question. An import file is read only on Aaru's server: Anthropic sees which kind of export it
is, how many rows it has and at most its first 20 rows, never the whole file. A file is kept for
at most an hour, so a follow-up question can still use it, then deleted. The chat keeps only
a note of the file's name. If Aaru makes an import from a file, it is an import you review like
any other, and nothing is added to your library until you approve it.

**Voice.** If you speak your question, the audio goes to Aaru's server and is transcribed there,
on Aaru's own cluster. It is held in memory only while it is read, never stored, and never sent
to anyone else. Only the words it was turned into are kept, as part of the chat.
On the web the recording passes through Aaru's web server on its way there and is not kept
there either.

**Read aloud.** After a spoken question Aaru reads its answer aloud, unless you mute it. On
iPhone and Mac the system voice does this on the device. On Android Aaru uses only a voice that
your phone's speech service marks as working without a network; when it has none for the language,
Aaru shows the answer and does not read it. On the web Aaru reads aloud only with a
voice your browser runs on your device; when the browser has only online voices, which would send
the answer's text to the browser's maker, Aaru shows the answer and does not read it.

**Aaru Plus.** Plus is bought through Apple in the Aaru app on iPhone, iPad or Mac; Aaru never
sees your card or Apple ID. Apple sends Aaru a signed record of the subscription: which plan,
when it renews or ends, whether it was refunded, and a random purchase id. Aaru keeps that record
with your account so every device, and the website, knows you have Plus. Deleting your account
deletes it; cancelling is done in your Apple account settings.

**Importing your Stremio history.** If you choose to, you approve a code on stremio.com (your
Stremio password never reaches Aaru). Aaru then reads your Stremio library once, signs that
session out at once, and does not keep Stremio's session key. What it read becomes an import you
review like any other.

**Notifications.** If you turn on new-episode, group mention or group invite alerts, Aaru stores
your device's push token and those settings, and which groups you muted. A mention alert names who
tagged you and in which group and channel, never what they wrote. In a browser, it stores the subscription your browser hands over: an address at your
browser's push service (Google, Mozilla, Apple or Microsoft) and the keys that encrypt each alert so
only your browser can read it. Turning alerts off in that browser, or deleting your account, removes
it. A new-episode alert also uses the time zone Aaru already keeps for your points and streaks, so
an episode known only by its date is not announced the evening before where you are.

**Concerts.** If you choose a city for "Concerts near", Aaru stores its name, region, country and
a position rounded to about a kilometre, until you remove it in Settings. "Use my location"
asks your device for an approximate position once; it is rounded the same way, used for that
one search, and never stored or logged. To find concerts by your artists, Aaru looks up the
artists of the albums in your library; that list is catalog data, not about you. When you search
concerts by an artist's name, the name is used for that search and cached with its results for
a few hours, shared by everyone who searches the same name; it is not logged or tied to you.
"Anywhere" sends no area at all: the distance to your city is worked out on Aaru's server.

**Sports.** The leagues, teams and players you follow in Sports, and the country you choose for
"Where to watch", are stored until you unfollow, clear the country, or delete your account. A
match or card you star is stored with its name, league and start time until you unstar it, and
is deleted on its own 7 days after it starts. They appear only in your Sports tab: never on your
profile, to friends, in your library or in your stats. The export includes them.

**Sports alerts.** If you turn on sports alerts, Aaru sends a notification when a match of a team
or player you follow, or of a match you starred, kicks off, when it scores, and at full time, and
one for each fight result on a card of a promotion or fighter you follow or a card you starred; on iPhone a match can also show its live score
on the Lock Screen. They go through the same push tokens as other alerts. To send each alert once,
Aaru keeps which ones it sent you for a few days, and the last score it saw for each match
(which is not about you). Turning sports alerts off stops all of it.

**Hiding spoilers.** If you turn on Spoiler-Shield, Aaru stores what you asked it to hide (scores,
match length, the details of episodes you have not watched), the shows, teams and leagues you set
apart from that, and which matches and episodes you chose to reveal, so a reveal on one device holds
on the others. While something is hidden for you, Aaru's server leaves it out of what it sends to
your devices, notifications included. Turning Spoiler-Shield off keeps these choices for the next
time; you can remove each one, and deleting your account deletes them all. Nobody else sees them, and
the export includes them.

**Error reports.** When the app, the website, the browser extension or Aaru's server hits an
error or crashes, or the app on iPhone or Mac stops responding for a few seconds, it sends a
report to Sentry: what failed, where in Aaru's code, the device or
browser type and app version, and the page address without anything after the `?`. It never
includes your name, email, what is in your library or what you wrote. On Netflix, Disney+ and
Prime Video the extension reports only the site, never the page you were on.

**Server logs and health.** Aaru's server keeps a log line for each request (what was asked for
as a route, how long it took, and whether it worked) and counts of the same, so the developer can
see that Aaru is up and where it is slow. Tokens and sign-in addresses are removed before a line
is written, and a line never holds your name, your email, what is in your library or what you
wrote. They go to Grafana Cloud.

**Product counts.** Aaru's server notes a few events so the developer can see which parts of Aaru
are used: an account was created and how (Apple, Google or email), an import finished and from
where, a title was added or changed and by whom (you, an agent, an import or a player), a list or
group was created, a friend was added, an agent's request was approved or declined, the Tonight
strip showed something today, one of its picks was started within six hours, or you answered a
pick with "not tonight" or "not for me", a capture was sent (as text, a link or a picture) and its
plan approved or discarded, Aaru Plus was bought
(and which plan), a share link was made or opened (and whether it points to a title, a match,
a concert or a list), someone began saving a list you shared (and whether their account was new), or you asked Aaru something from the owl (a count only, with no text of the question
or the reply), and that you opened Aaru that day and in which app (iPhone or iPad, Mac, web or
Android): at most once a day for each, never what you opened or for how long. A share link's
events carry the sender's random id, never the id of whoever opened or saved it. Each event
carries only those words and your account's random id, never a title, a name, an email, text or
your IP address, and no profile is built from them. They go to PostHog, from Aaru's server. The
apps and the website send nothing to PostHog themselves; they only tell Aaru's server that they
were opened, and which app it was.

**Catalog data** (titles, posters, episode lists) is shared by everyone and is not about you.

## Who else is involved

Aaru only uses these services, and only for the purpose listed:

- **Hetzner** (Germany) runs Aaru's server and database and holds encrypted backups.
- **Cloudflare** serves the website at aaruapp.com and its DNS.
- **Apple** for Sign in with Apple, push notifications and selling Aaru Plus; **Google** for Sign in with Google.
  When you delete an account that signed in with Apple, Aaru tells Apple to revoke that sign-in.
- **Your browser's push service** (Google, Mozilla, Apple or Microsoft) carries browser alerts. It
  sees an encrypted message and when it was sent, never its text.
- **Resend** sends sign-in emails, so it receives your email address and that email.
- **Trakt**, only if you connect it, for importing your history.
- **MyAnimeList**, only if you connect it, to keep your anime list there in step with Aaru.
- **Anthropic**, only if you allowed AI data sharing (above), and then only when someone tags
  @aaru in a group, to write Aaru's answer, when you
  send a capture, to read the titles in it, or when you ask Aaru from the owl, to write the
  answer. It receives what is described under "Aaru in groups" and "Capture" above. When you ask
  Aaru, it receives your question, the recent turns of that chat, the name of the screen you are
  on, your time zone, the title you are looking at or asking about with how far you are in it,
  and the parts of your own library, lists, stats, favorites, listens and followed sports that
  Aaru reads to answer. When you ask how a title is rated, it also receives that title's public
  score and the start of a few public user reviews from TMDB or AniList. When Aaru searches the
  web for an answer, Anthropic runs the search and returns the pages it found (above). It never
  receives your friends' or groups' data. It gets all of this
  through its API and does not train on it.
- **Stremio**, only if you connect it. Your Stremio app asks Aaru for your rows and reports
  what you play. If you import your Stremio history, Aaru's server reads your Stremio library
  once with the code you approved, then signs out. Aaru also asks Stremio's public catalog
  (Cinemeta) for a show's episode list by its IMDb id, never who you are.
- **TMDB, TVmaze, AniList, Open Library, MusicBrainz and ListenBrainz** provide catalog data.
  Aaru's server sends them what you search for and catalog ids, never who you are.
- **Wikidata** says how titles relate (a film's book, a book's sequel, a series' story order)
  for a title's relation graph. Aaru's server sends it catalog ids only, never who you are or
  what is in your library; your own marks on the graph come from Aaru's database.
- **Last.fm and ListenBrainz**, only if you import your listening from them. Aaru's server sends
  the username you type and reads that account's public listening history.
- **JustWatch**, through TMDB, says where a show streams in your country on Discover's On air
  view, and where a film or show streams, rents or sells on its title page. Your app reads the
  country from your device's language settings and sends it with those requests only. Aaru never
  stores it, and TMDB and JustWatch never receive it: the server fetches every country's list
  once and picks yours. "All options" opens TMDB's website in your browser, which then sees your
  visit as any website does.
- **Ticketmaster** lists concerts. Aaru's server sends it an area of about 5 km around your
  city or approximate position, a distance, artist names from albums people have added, and an
  artist name you search for, never who you are. Tickets are bought on Ticketmaster's site, under its own terms.
- **TheSportsDB** provides sports leagues, teams, players, fixtures, scores and TV listings. Aaru's
  server sends it what you search for in Sports and the ids of what people follow, never who you
  are or your country.
- **Open-Meteo** turns the city you type for "Concerts near" into a place. It receives that
  text only.
- **Grafana Cloud** receives the server logs and health counts described above, from Aaru's
  server only.
- **Sentry** (Germany) receives the error reports described above.
- **PostHog** (European Union) receives the product counts described above, from Aaru's server
  only.

## How long it is kept

Everything stays until you delete it or delete your account. Deleting your account removes
it from the live database immediately. Encrypted backups are kept for 30 days, and one
backup a month is kept for 12 months, so a deleted account is fully gone from backups
within a year. Error reports are deleted within 90 days and product counts within a year.

## Your choices

- **Delete your account:** Settings → Delete account, in the app or on the web.
- **Export:** Settings → Export your data, in the app or on the web. JSON has your account, library,
  lists, shelves, favorites, friends, blocks, groups, listens, followed sports and chats. It leaves
  out daily usage counts, the history behind Undo, plans Aaru proposed and import records. CSV opens
  in a spreadsheet and imports back into Aaru.
- **AI data sharing:** Settings → Your data → AI data sharing, in the app or on the web. Off
  until you allow it; turn it off again at any time.
- **Delete your chats:** one chat from the owl's History or Settings → Your data, or all of them
  with Settings → Delete my chats with Aaru. The daily count of questions you
  sent, which holds no text, stays to enforce the daily limit and is removed with your account.
- **Questions or requests:** privacy@aaruapp.com.

Aaru is run by an individual developer based in the European Union. You have the rights the
GDPR gives you: access, correction, deletion, portability and objection.
