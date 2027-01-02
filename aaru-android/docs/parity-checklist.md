# Parity checklist: iPhone to Android

One row is one behaviour of the iPhone app that someone can notice or that protects their data, taken from the Swift code at `e73cc34c` (2026-12-29). When the Swift code and a row disagree, the code decides.

**Tick a row only when a named test or flow asserts all of it, or a recorded side-by-side check with an iPhone passed.** Name it in the Proof column. A screenshot test proves only how something looks, so it never ticks a row. When an iPhone change is noticeable, add a row or open the old one again.

- **Proof** of an open row is `built, unproven` (the code is there, no test asserts it) or `not built`.
- **Id** is the item in [`PLAN.md`](../PLAN.md) §8, which holds the order, the milestones and the status. Differences made on purpose are in the list at the end, not in the tables.
- Swift names are files in `aaru-ios/` or `aaru-api/`. Tests are under `src/test` of their module. The flows in `maestro/` are run by hand on an emulator, not in CI.
- No row has been checked on a real phone or side by side with an iPhone yet.

## Sign-in and session

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Signed out, the app opens on Welcome with "Continue with email" | `RootView`, `WelcomeView` | AND-010 | `maestro/sign-in.yaml` |
| ☐ | Welcome shows the owl, the privacy line, three pillars, and links to Terms and Privacy; after the server ends a session it says "You were signed out. Sign in again." | `WelcomeView`, `RootView` | AND-010 | built, unproven |
| ☐ | The owl on Welcome is 3D and follows a finger; a still image with reduced motion or low power | `Owl3DView`, `OwlMotion` | AND-096 | not built |
| ☐ | Continue with Google; hidden when not set up; closing its page is not an error | `GoogleSignIn` | AND-011 | not built |
| ☐ | Sign in with Apple reaches the same account | `AuthFlow` | AND-013 | not built |
| ☑ | "Send code" waits for an address with "@"; a code pasted with spaces or words around it is read as six digits | `EmailSignInSheet` | AND-012 | `EmailSignInScreenTest`: `an address can be sent once it looks like one`, `a code pasted as the email writes it is six digits` |
| ☑ | A wrong code shows the server's message, and the right one then signs in | `EmailSignInSheet` | AND-012 | `maestro/sign-in.yaml` |
| ☑ | Going back to change the address keeps it, and a code still on its way then changes nothing | `EmailSignInSheet` | AND-012 | `EmailSignInScreenTest`: `starting over keeps the address typed`; `EmailSignInViewModelTest`: `a code that arrives after cancelling changes nothing` |
| ☑ | The app opens signed in after it was closed; its token is stored sealed, and without the key the user signs in again | `SessionKeychain`, `SessionStore` | AND-005 | `SessionManagerTest`: `a stored session opens signed in and is sent`; `EncryptedTokenStoreTest`: `keeps the token sealed, and forgets it`, `a token sealed with a key that is gone is no session` |
| ☑ | A refused token signs out once, however many requests were out; a late refusal of an old token leaves the new session alone | `SessionMiddleware` | AND-005 | `SessionManagerTest`: `signs in, gets a 401, and every repository resets once`, `a late refusal of the last session leaves the new one alone` |
| ☑ | Aaru's server gets the token and the time zone; no other host does | `SessionMiddleware`, `TimeZoneMiddleware` | AND-005 | `SessionInterceptorTest`: `sends the bearer token and the time zone`, `another host gets neither the token nor the time zone, and cannot end the session` |
| ☑ | Signing out tells the server and always ends on the device, offline too | `SessionStore`, `AppServices` | AND-005 | `SessionManagerTest`: `signing out tells the server and forgets everything here`, `signing out works offline, and with a session the server already ended` |
| ☑ | After a sign-out nothing of the last user's library, Home, lists or imports is left, nor comes in late | `AppServices` | AND-005 | `LibraryTest`: `an answer for the last user is kept nowhere`; `HomeRepositoryTest`: `signing out leaves nothing, on the device either`; `ListRepositoryTest`: `nothing of one user's is left for the next, nor comes in late`; `ImportRepositoryTest`: `nothing of one user's is left for the next` |
| ☑ | A Sign out button; "Sign out other devices" asks first | `AccountPage` | AND-016 | `AccountScreensTest`: `signing out happens at once`, `other devices are asked about first`; `AccountRepositoryTest`: `signing out ends this session`, `other devices are signed out, and this one is not` |
| ☑ | Delete account: offers the export, asks first, asks to sign in again when the server wants it; a failure keeps the account | `DeleteAccountPage` | AND-016 | `AccountScreensTest`: `a copy of everything is offered before the account goes`, `an account is asked about before it is deleted`, `an old session is offered to sign in again`; `AccountRepositoryTest`: `an old session has to sign in again before it deletes the account`, `an account that was not deleted is kept` |
| ☑ | Each time the app comes to the front, signed in, counts as one open | `MainTabs` | AND-005 | `OpenedReporterTest`: `each time the app comes to the front is one open, on Android`, `signed out there is nobody to count, until they sign in` |
| ☐ | Crash reports carry errors only, nothing personal | `CrashReporting` | AND-006 | not built |

## Getting around and links

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | Four tabs on a phone: Tonight, Library, Calendar, Explore, with Search as a button of its own | `MainTabs`, `AppTab` | FLD-004 | built, unproven: `maestro/sign-in.yaml` is written for it and has not run |
| ☐ | Each tab keeps its own screens; tapping the open tab goes back to its first | `MainTabs`, `AppRouter` | AND-004 | built, unproven |
| ☐ | Explore has Today, On air, Seasons and Groups, and one kind selector that opens Sports, Books, Manga and Music | `ExploreBar`, `KindMenu` | FLD-004 | Today, On air, Seasons and the kind menu are built (`DiscoverScreenTest`, `SportsHereViewModelTest`); `maestro/kinds.yaml` has not run since; Groups is not built |
| ☐ | A wide window's sidebar also holds your groups and an account row | `SidebarGroups`, `AccountRow` | FLD-004 | not built (a rail with the four tabs; the account button is in each tab's top bar) |
| ☐ | The account button on every tab opens Profile, Insights, Achievements, Recaps, Settings and Sign out | `AccountMenu` | FLD-004, AND-093 | Settings and Sign out are built (`AccountMenuTest`); the other four pages are not |
| ☐ | `aaru://` links open a title in a sheet, a Settings page, Groups or one channel | `AppRouter`, `GroupLink` | AND-070 | a title and a match open as pages (`LinkActivityTest`, `FromSearchTest`), and Trakt's return works; Settings pages (AND-093), Groups and channels (AND-081) are not built |

## First run and AI sharing

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | A new account gets the first run once; a check that fails or takes over 5 s opens the app instead | `OnboardingGate` | AND-014 | `StandingRepositoryTest`: `a check that fails opens the app, and is asked again the next time`, `a check that takes too long opens the app, and is asked again the next time`, `the end of the first run opens the app at once and is told once`; `maestro/first-run.yaml` |
| ☑ | "What do you keep?", then one picker per kind; a tap goes through the statuses and holding lists them; Skip works on every screen and keeps what was saved | `KindsStep`, `PickerStep` | AND-014 | `FirstRunViewModelTest`: `each kind chosen gets a picker, which loads its rows once`, `a tap goes through the statuses, and off again`, `Skip ends the first run, and what was saved stays saved`; `FirstRunScreenTest`: `holding a poster lists the statuses, and takes it off`, `without a kind there is no way on but Skip` |
| ☑ | Each screen's picks are saved as one action; a failed save keeps the picks and offers "Try again" | `OnboardingModel` | AND-014 | `FirstRunViewModelTest`: `a screen's picks are saved as one action, and nothing without picks`, `a failed save keeps the picks and stays, and is tried again`; `FirstRunScreenTest`: `picks that were not saved say why, and can be tried again` |
| ☑ | Favorites, up to 10 per kind in the order tapped, then related titles | `FavoritesStep`, `RelatedStep` | AND-014 | `FirstRunViewModelTest`: `favorites are the finished picks, starred in the order of taps`, `a kind has ten stars`, `related titles are waited for, and planned as one action` |
| ☑ | "Bring your history instead" imports inside the first run, which goes on while the import works | `HistoryStep` | AND-014 | `FirstRunViewModelTest`: `bringing a history takes the pickers' place, and favorites come from what landed`, `an import that has not landed leaves nothing to star`; `FirstRunScreenTest`: `the import's pages have the flow's own way on, and say what a plan waits for`, `an import begun before is named, with the way back to it`; `maestro/first-run-import.yaml` |
| ☐ | Alerts are offered, with a sample, only when a show or anime is being watched | `NotificationsStep` | AND-014, AND-040 | not built (rule ported: `OnboardingTest`) |
| ☑ | AI sharing is asked once in the first run, and in place when a feature needs it: Allow, Don't allow, Not now | `AISharingStep`, `AISharingAsk` | AND-015 | `FirstRunScreenTest` (the first run's two answers); `CaptureViewModelTest`: `without a yes the question comes first, and what was typed waits for it`, `a yes taken back on another device brings the question here`; `CaptureScreenTest`: `the question in place takes Allow or Not now, and says why an answer was not saved`; `maestro/capture.yaml` |

## Search and adding

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | It searches 300 ms after typing stops, from two letters | `SearchModel` | AND-022 | `SearchViewModelTest`: `asks once typing stops, for two letters or more` |
| ☑ | One kind or all; under All, "Search Books for …" repeats the search there | `SearchView`, `SearchRows` | AND-022 | `CatalogRepositoryTest`: `asks for one kind by the server's name for it, or for all`; `SearchScreenTest`: `books are searched on their own` |
| ☑ | A failure is never "no results", and can be tried again | `SearchModel` | AND-022 | `SearchViewModelTest`: `a failure is not nothing found` |
| ☐ | A line says when some results are missing | `SearchView` | AND-022 | built, unproven |
| ☑ | One tap adds as planned; holding offers the other statuses in the kind's words, and "Add to a list…" | `AddMenu`, `SearchRows` | AND-022, AND-032 | `SearchScreenTest`: `a tap adds as planned, holding chooses`, `holding also offers a list` |
| ☑ | Two quick taps add once, and a refusal says why | `SearchModel` | AND-022 | `SearchViewModelTest`: `adds once, and shows it as the library's when it is` |
| ☑ | Opened from a list, it adds to that list and marks what is on it already | `SearchView` | AND-032 | `SearchViewModelTest`: `opened from a list it adds to that, and not to the library`; `SearchScreenTest`: `for a list, what counts is what is on it` |
| ☑ | "Ask Aaru" sends the words typed to the assistant | `SearchView` | AND-098 | `SearchScreenTest`: `what was typed is offered to Aaru as it is, while there is somebody to ask`, `it is offered once wherever a search ends, and never while a title is picked for something else`; `AssistantHostTest`: `what was typed in Search is asked as the card opens, and turning the phone does not ask again` |

## Library

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Opens with the last library before the server answers, then takes in what changed; a title removed on another device goes; a sync asked for during a sync runs once more | `LibraryModel`, `LibraryCache` | AND-021 | `LibraryTest`: `opens with the last library before the network answers, then brings in what changed`, `a sync asked for during a sync asks once more` |
| ☑ | Offline keeps the last library; a failed first load is never "empty" | `LibraryModel`, `LibraryView` | AND-021 | `LibraryTest`: `offline keeps the last library and says why`; `LibraryViewModelTest`: `a failure never reads as an empty library, and neither does a sync on its way` |
| ☑ | Status tabs count the titles of the chosen kind | `LibraryView` | AND-023 | `LibraryViewModelTest`: `counts the chosen kind in each status` |
| ☑ | The filter finds a title by its name or its maker, inside the chosen kind and status | `LibraryView` | AND-023 | `LibraryViewModelTest`: `words find a title by its maker too, inside the chosen kind and status` |
| ☑ | Posters or rows is remembered | `LibraryView` | AND-023 | `DisplaySettingsTest`: `each screen remembers its own layout, and says when none was chosen` |
| ☑ | What is in progress or being watched again comes first, latest activity first; it steps aside for a filter or another status | `NowSection`, `LibraryModel+Now` | AND-023 | `NowTest`: `now holds what is in progress or being rewatched, newest activity first`; `LibraryViewModelTest`: `now leads, until another status or a word leads instead` |
| ☑ | A card marks the next episode or chapter, or asks for a book's page, digits only; it waits while a step is on its way | `LibraryCards` | AND-023 | `NowTest`: `a show ticks its next episode, and finishes only when there is none`, `a manga reads its next chapter`; `LibraryScreenTest`: `a card takes the next step, and waits while one is on its way`, `a book asks for its page, numbers only` |
| ☑ | A step says what it did, with Undo | `LibraryModel+Now`, `UndoToast` | AND-023 | `LibraryScreenTest`: `each write is said in the words of what it was on`; `LibraryViewModelTest`: `one write at a time for a title, and it says what came of it` |
| ☑ | A group's page keeps the backlog apart and closed, and sorts by recent, what airs next, or name | `NowGroupView` | AND-023 | `LibraryScreenTest`: `the backlog opens, and a row finishes a title`; `NowTest`: `sorts by name or by what airs next, and those that do not air stay in order` |
| ☐ | On a group's page a swipe marks the next step | `NowGroupView` | AND-023 | not built |
| ☑ | "Mark watched" is offered for a film or a show with something left, never for a book; a whole show is one action, and Undo brings back what was | `MarkWatched` | AND-023 | `NowTest`: `mark watched is for a film or a show with something left`; `LibraryScreenTest`: `a book is not offered as watched`; `LibraryTest`: `marks a show watched, and undo brings back what was` |
| ☑ | Removing asks first; a refusal keeps the title | `LibraryView` | AND-023 | `LibraryScreenTest`: `removing asks first`; `LibraryTest`: `adds a title, removes one, and a refusal changes nothing` |
| ☐ | An empty library offers Search and "Bring your history"; no match offers "Clear filters" | `LibraryView` | AND-023 | built, unproven |
| ☑ | Lists are one tap away, and holding a title puts it on one | `LibraryView` | AND-032 | `LibraryScreenTest`: `the lists are one tap away, and so is putting a title on one` |
| ☐ | Library's View menu leads to Titles, Lists, Worlds and History | `LibraryViewMenu` | FLD-004, AND-053 | built (`LibraryScreenTest`); not seen on a device |

## Title page

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | Backdrop, poster, "2022 · Show · 48 min · Returning series", and how far along it is | `TitleRoomParts` | AND-024 | built, unproven |
| ☑ | It opens with what the device has; no episode can be ticked until the ticks are known | `TitleDetailModel` | AND-024 | `TitleViewModelTest`: `shows the shelf's item at once, and nothing to tick until the ticks are known` |
| ☑ | One button marks the next episode; status is chosen in the kind's words; the menu marks the whole show | `TitleRoomSections` | AND-024 | `TitleScreenTest`: `the next step, the status and the whole show` |
| ☑ | "Caught up" names the next air date, never for a show that is over; a date with no time keeps its day in every time zone | `TitleRoomParts` | AND-024 | `TitlePageTest`: `caught up says what airs next, and is never said of a show behind, finished or over`; `TitleScreenTest`: `a date alone stays its day, and a time is told in the user's own zone` |
| ☑ | Rating is a slider from 0 to 10 in half points; 0 is a rating; Clear removes it; a run of changes is saved once | `RatingSlider` | AND-024 | `TitleScreenTest`: `the slider steps by half points, and not rated rests at 5 without saying so`; `TitleViewModelTest`: `a run of changes to the rating is one action, a 0 is a rating, and the same again is none` |
| ☐ | Owned switch; book percent; manga chapter and volume with "of N"; not rated rests in the middle of the slider, and a rating changed just before leaving is still saved | `TitleRoomSections`, `RatingSlider` | AND-024 | built, unproven |
| ☑ | A book's page is saved only when it is another number, and keeps what is being typed when the page reloads | `TitleRoomSections` | AND-024 | `TitleScreenTest`: `a page is saved once it is another, and a change elsewhere keeps what is being typed` |
| ☐ | A changed page or chapter is saved when its field loses focus | `TitleRoomSections` | AND-024 | not built (it waits for Save) |
| ☑ | A note is saved with "Save note", and an emptied one is removed | `TitleRoomSections` | AND-024 | `TitleScreenTest`: `a note keeps its words until they are saved`; `TitleViewModelTest`: `an emptied note is cleared` |
| ☑ | Season map, specials last; a tap ticks; holding shows the episode with its date and length, and from there the previous and next one across seasons | `SeasonMap`, `EpisodeSheet` | AND-024 | `TitlePageTest`: `seasons go in order, specials last and in no count`, `previous and next cross seasons and stop at the ends`; `TitleScreenTest`: `a cell ticks, a long press shows the episode, and one not out yet only shows itself` |
| ☑ | An episode that has not aired cannot be ticked | `TitleDetailModel` | AND-024 | `TitleScreenTest`: `an episode that has not aired cannot be ticked` |
| ☐ | One that was ticked before it aired can be unticked | `TitleDetailModel` | AND-024 | built, unproven |
| ☑ | The season being watched starts open, and a season is marked in one tap | `TitleRoomSections` | AND-024 | `TitleScreenTest`: `the season being watched is open, and stays open once it is done` |
| ☑ | A tick shows at once and goes back, with the reason, when refused | `TitleDetailModel` | AND-024 | `TitleViewModelTest`: `a tick shows before it is saved, another goes on beside it, and the same twice is one`, `what the server refuses goes back, and says why` |
| ☑ | Choosing Watched on a show marks every aired episode | `TitleDetailModel` | AND-024 | `TitleViewModelTest`: `Watched on a show ticks what has aired, and shows what the server made of it` |
| ☑ | Each change says what it did; Undo brings the page back | `TitleDetailModel`, `UndoToast` | AND-024 | `TitleScreenTest`: `each write is said in a few words`; `TitleViewModelTest`: `undo reads the item again` |
| ☑ | Episodes that failed to load say so and never read as none; a title is "Not in your library" only once the server says so | `TitleDetailView`, `LibraryEntryDestination` | AND-024 | `TitleScreenTest`: `episodes that did not load say so, and never read as none`; `TitleViewModelTest`: `offline shows what the shelf has, and only an item the server lacks is missing` |
| ☑ | The menu puts the title on a list, and removes it after asking | `TitleDetailView` | AND-024, AND-032 | `TitleScreenTest`: `a title goes on a list, and removing it asks first` |
| ☑ | Where to watch opens the browser and credits JustWatch; a way to watch with nothing in it is left out | `TitleWatch` | AND-024 | `TitleScreenTest`: `where to watch opens the browser, and an album lists its discs` |
| ☑ | An album lists its discs, with the count and the length | `AlbumTracklist` | AND-024 | `TitlePageTest`: `an album's discs and length`; `TitleScreenTest`: `where to watch opens the browser, and an album lists its discs` |
| ☑ | Related titles with their status and "Start here"; "Add the chain"; the Graph | `TitleRelated`, `RelationGraphCanvas` | AND-055 | `GraphScreenTest`: `a page groups its related titles, with where the user is with each and where to start`, `a title opens, and the graph can be centred on any other`, `the story's order is offered only where there is one, and the chain waits while it is planned`; `GraphViewModelTest`: `the chain is planned once, in the order on screen` |
| ☑ | "From here": more by the same people, one person at a time on a phone | `TitleTree` | AND-056 | `TreePanelTest`: `a phone shows one person at a time, and always the series and the adaptations`, `a tablet starts with everybody`, `a title of the library opens its page there, and another the catalog's`; `TreeViewModelTest`: `a finish opens the tree as it is now, once` |
| ☐ | Friends' posts about the title with "Write about this"; the menu has Discuss in a group, Recommend to friends and Share | `TitleFromFriends`, `TitleDetailView` | AND-072, AND-073, AND-075, AND-084 | not built |

## Watching again, the catalog page and History

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | During a rewatch, ticks go to it and never change the first watch; a switch shows the first watch | `TitleRevisit`, `TitleDetailModel+Runs` | AND-027 | `TitleViewModelTest`: `ticks go to the open rewatch, or to the first watch while that is on screen` |
| ☑ | A rewatch shows its count and progress, can be finished or stopped, and a finished one can be removed | `TitleRevisit` | AND-027 | `TitleScreenTest`: `a rewatch is counted, ticked to its end, or stopped` |
| ☑ | A film can only be logged again; a book is "read again" | `TitleRevisit` | AND-027 | `TitleScreenTest`: `a film is only logged again, and a book is read again` |
| ☑ | A title outside the library opens a page that adds nothing by itself; one tap adds it as planned, the menu has the other statuses; once added it becomes the title's own page | `TitlePreviewView` | AND-025 | `CatalogViewModelTest`: `looking adds nothing, and what loaded is not asked for again`, `an add is sent once and lands in the title's own page`; `CatalogScreenTest`: `one tap plans it, and the menu has every status but dropped` |
| ☐ | The catalog page puts a title on a list | `TitlePreviewView` | AND-032 | built, unproven |
| ☐ | The catalog page shows related titles and Share | `TitlePreviewView` | AND-055, AND-072 | not built |
| ☑ | History is the last 200 actions, newest first | `HistoryModel` | AND-026 | `JournalTest`: `reads as many actions as the server gives, newest first` |
| ☐ | Each line says who did it and how long ago | `HistoryView` | AND-026 | built, unproven |
| ☑ | Undo asks first and says how many titles it puts back; what is undone, and an undo, offer none | `HistoryView` | AND-026 | `SettingsScreensTest`: `an undo is asked about first, with how much it puts back`, `what is undone, and an undo, have no button` |
| ☑ | Something already undone elsewhere says so, and the list is read again | `HistoryModel` | AND-026 | `HistoryViewModelTest`: `undone elsewhere already says so, and shows it` |

## Home

The Home of a phone, which a phone keeps when it is turned on its side (HOME-001 in `BACKLOG.md`). The table after it is a tablet's.

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | On a phone, TV shows and Anime being watched come first as two short lists: four rows, then "All N"; each row says the next episode, how many are left, and "New" for a week | `WatchingList`, `WatchingListView` | AND-030 | `WatchingTest`: `the section watched last comes first`, `a new episode leads, then what was watched last`, `shows that are up to date go last, the next to air first, with nothing to mark`; `HomeScreenTest`: `a phone opens on what is being watched, and leaves out what has its own page`, `the rest of a list and the backlog open on the Watching page`; `maestro/watching.yaml` |
| ☑ | One tap on a row's check marks the next episode, with Undo; holding offers "Mark show watched" | `WatchingListView` | AND-030 | `HomeScreenTest`: `a row opens its title, its check marks what is next, and holding marks all of it`; `HomeViewModelTest`: `a check goes to the library, and can be taken back`; `maestro/watching.yaml` |
| ☐ | Holding a row also offers "Watching now…" | `WatchingListView` | AND-086 | not built |
| ☑ | A Backlog line opens the backlog; Discover's rows show only when there is nothing to go on with | `HomeSections`, `WatchingListView` | AND-030 | `HomeScreenTest`: `the rest of a list and the backlog open on the Watching page`, `a phone with nothing to list shows what is out there, under the welcome` |
| ☑ | On a phone, Tonight, the Continue watching cards, Start watching, Unfinished, the last import, the last 7 days, the status counts and the list chips are left out | `HomeSections` | AND-030 | `HomeScreenTest`: `a phone opens on what is being watched, and leaves out what has its own page` |
| ☑ | The header says the part of the day and how many episodes air today; on a phone it does not count what is in progress | `Tonight`, `HomeSections` | AND-030 | `HomeScreenTest`: `a phone opens on what is being watched, and leaves out what has its own page` |
| ☑ | The Watching page opens as rows on a phone and as cards elsewhere, until the user picks | `NowGroupView` | AND-023 | `LibraryScreenTest`: `a group opens as rows on a phone`, `a group opens as cards on a phone where the user chose them`, `a group opens as cards on a tablet` |
| ☑ | Reading and Listening show what is in progress in the library | `ReadingRow`, `HomeCards` | AND-030 | `HomeViewModelTest`: `the rows come from the library too, and an album is not started here` |
| ☐ | A Reading card takes the next page or chapter, or finishes, with Undo | `ReadingRow` | AND-030 | built, unproven |
| ☑ | Airing soon lists what is unwatched from today on; one opens its sheet, the row opens the calendar | `HomeSections` | AND-030 | `AiringsTest`: `from today on, unwatched, by day, with no known time first`; `HomeScreenTest`: `an airing opens up close, and the row leads to the calendar` |
| ☐ | Now playing, read again every 30 s while Home is open | `NowPlaying`, `NowPlayingCard` | AND-086 | not built |
| ☑ | Offline, Home opens from the last load; a failed first load is never an empty Home; a part that fails leaves the others alone | `HomeCache`, `HomeModel` | AND-030 | `HomeRepositoryTest`: `opens with the last Home, offline too, and says why it is old`, `a part that fails keeps what it had, and the rest come in`; `HomeViewModelTest`: `a failure never reads as an empty Home, and neither does a load on its way` |
| ☑ | It is read again on a pull and after a library change | `HomeScreen`, `HomeModel` | AND-030 | `HomeRepositoryTest`: `asks again only for a reason`; `HomeViewModelTest`: `it is read when it comes into view, and again when the library changes` |
| ☑ | Coming back to the app reads it again when the last load is over 30 minutes old | `WatchingList`, `HomeScreen` | AND-030 | `HomeRepositoryTest`: `asks again only for a reason`; `HomeViewModelTest`: `it is read when it comes into view, and again when the library changes` |
| ☑ | With nothing to go on with, Home leads to Search | `HomeModel+Empty` | AND-030 | `HomeScreenTest`: `with nothing to go on with it leads to search and to the library` |

On a tablet's window (iPad and Mac on the Apple side):

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Tonight leads in the server's order; it can be marked, opened or set aside | `Tonight`, `TonightCard` | AND-030 | `HomeViewModelTest`: `Tonight leads as the server says, and Continue watching leaves its show out`; `HomeScreenTest`: `Tonight is marked, opened and set aside` |
| ☑ | A Continue watching card moves to the next episode at once, and back when it is not saved | `HomeModel`, `HomeCards` | AND-030 | `HomeRepositoryTest`: `a tick goes to the first watch, moves the card on at once, and comes back when it is not saved` |
| ☑ | "All N", Unfinished and the status counts each lead where they say | `HomeSections`, `HomeSummary` | AND-030 | `HomeScreenTest`: `each row leads where it says` |
| ☑ | The last import and the lists open from Home | `LastImportCard`, `HomeSections` | AND-032, AND-033 | `HomeScreenTest`: `the last import opens, with how far it is`, `a list opens, and the row leads to all of them` |
| ☐ | Discover's rows follow the kinds the user keeps; none is empty | `HomeModel+Discover` | AND-030 | built, unproven (only the rule: `HomeRowsTest`) |
| ☑ | A Discover card opens, adds as planned, and knows what is in the library | `DiscoverCard` | AND-030 | `HomeScreenTest`: `Discover opens what the library has, shows what it has not, and adds it` |
| ☐ | The streak, the recap's banner, and the way from the last 7 days to Insights | `HomeSections`, `RecapBanner` | AND-090, AND-091, AND-092 | not built |
| ☐ | Requests, the last import, the week and the lists sit in a side column | `HomeScreen` | AND-030 | not built |

## Calendar

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Week, Month or Missed, the filters and the grouping are remembered | `CalendarScreen`, `CalendarFilter` | AND-031 | `DisplaySettingsTest`: `the calendar opens as it was left, and what it does not know is not chosen` |
| ☑ | Weeks start on Monday; on a phone a strip of days over one day at a time, by tap or swipe | `WeekDayPager` | AND-031 | `DaySpanTest`: `a week starts on a Monday, across months and a change of the clocks`; `CalendarScreenTest`: `a week shows its days, and one of them`, `a swipe goes to the next day, and a day chosen elsewhere is followed` |
| ☑ | On a wide window a week is seven columns and moves by a day | `WeekGridView` | AND-031 | `CalendarScreenTest`: `a wide week is seven days, and moves by one` |
| ☑ | A day of the month opens, and the agenda under the month starts there | `MonthView`, `DaySheet`, `AgendaList` | AND-031 | `CalendarScreenTest`: `a day of the month opens over it, and the agenda starts there` |
| ☐ | A month's day shows two posters and "+N", with a ring for a premiere or finale | `MonthGridView` | AND-031 | built, unproven |
| ☑ | An episode with a date but no time stays on that date everywhere, first in its day | `CalendarFeed` | AND-031 | `CalendarStateTest`: `a date alone is on its own day, west of UTC too`; `CalendarLookTest`: `a date alone keeps its day everywhere, and a time is on the user's` |
| ☐ | Badges: Premiere, New season, Finale | `CalendarEpisodeRow` | AND-031 | built, unproven (only the rule: `CalendarLookTest`) |
| ☑ | Filters: hide watched, premieres or finales, shows or anime; clearing them keeps the grouping by channel, which puts the busiest first | `CalendarFilter`, `AiringChannels` | AND-031 | `CalendarLookTest`: `hides watched, keeps premieres or finales, and splits anime from shows`, `the busiest channel first, then by name, and no channel last`; `CalendarViewModelTest`: `it opens as it was left, and the filters clear without the rest` |
| ☑ | Missed holds the last 28 days by show, the oldest miss first, with the total length | `CatchUpView` | AND-031 | `CalendarStateTest`: `what was missed is of four weeks, whatever else is loaded`; `CalendarLookTest`: `missed is what aired without a tick, the oldest miss first`; `CalendarScreenTest`: `what was missed is a card per show, with the length of all of it` |
| ☑ | A tick shows at once, goes back when refused, and can be undone | `CalendarFeed` | AND-031 | `AiringRepositoryTest`: `a mark shows at once, is sent for the first watch, and is no reason to read again`, `a mark that was refused goes back`; `CalendarViewModelTest`: `a mark says what it did and can be undone` |
| ☑ | "Nothing airs" shows only once those days have loaded, and is told apart from what the filters hide | `CalendarScreen` | AND-031 | `CalendarStateTest`: `nothing airs only on days that have loaded`, `what the filters hide is told from what does not air` |
| ☑ | "Loading episodes for N shows…" asks again every 10 s for five minutes at most | `CalendarFeed` | AND-031 | `CalendarViewModelTest`: `shows still being loaded are asked about for five minutes at most`; `CalendarScreenTest`: `it says why there is nothing, and what can be done` |
| ☑ | Offline shows the last load and says so; a failed load can be tried again | `CalendarFeed` | AND-031 | `CalendarScreenTest`: `it says why there is nothing, and what can be done` |

## Lists

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Making or renaming a list keeps its dialog open until it is saved | `ListsView`, `ListsModel` | AND-032 | `ListsViewModelTest`: `a name is asked for until it is saved` |
| ☑ | Deleting asks first, takes the list away at once, and brings it back when refused | `ListsModel` | AND-032 | `ListsScreenTest`: `a list opens, is renamed, and is deleted only once that is confirmed`; `ListRepositoryTest`: `a deleted list is gone at once, and back when it is refused` |
| ☑ | A title on a list that is not in the library can be added from there | `ListItemRow` | AND-032 | `ListsScreenTest`: `a title opens, and only one outside the library is added` |
| ☑ | Titles are put in order by dragging; while the list is filtered, moving is not offered | `ListDetailView` | AND-032 | `ListsScreenTest`: `a row is dragged where it is dropped`, `nothing is moved among only some of the titles` |
| ☑ | Taking a title off a list leaves the library alone | `ListsModel` | AND-032 | `ListsViewModelTest`: `adding is to the library, and taking off leaves it alone` |
| ☑ | A roadmap opens on its steps; it can also be shown in order, where it is edited | `RoadmapSteps`, `ListDetailView` | AND-032 | `ListsScreenTest`: `a planned list opens on its steps, and is edited in its order` |
| ☐ | Steps show their notes, Optional, what to read side by side and what was not found | `RoadmapSteps` | AND-032 | built, unproven (only the rule: `ListsTest`) |
| ☑ | "Start here" is the first title not finished or dropped, never an optional one | `RoadmapSteps` | AND-032 | `ListsViewModelTest`: `a roadmap starts at the first title not finished or dropped`; `ListsTest`: `start here is the first title not finished or dropped, and never an optional one` |
| ☑ | The list picker marks lists that have the title, and makes a new one on the spot | `ListPickerSheet` | AND-032 | `AddToListViewModelTest`: `a list that has it says so, and is not asked again`, `a new list keeps its name until it is saved, and then has the title` |
| ☑ | A list has a Graph | `ListDetailView` | AND-055 | `ListsScreenTest`: `every list with titles has a graph, also one without steps`; `GraphViewModelTest`: `a list is drawn in its own order, and has no chain to add` |
| ☐ | A list with steps can be shared, the link updated, and sharing stopped | `ShareListSheet` | AND-072b | not built |
| ☐ | On a wide window the lists and one list are side by side | `ListsScreen` | AND-032 | not built |

## Imports

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | What is under way comes first, apart from what is done | `ImportPage` | AND-033 | `ImportsViewModelTest`: `what is under way is apart from what is done, and both follow the page` |
| ☐ | Every source is listed, with how to get its file; an import that made a list opens it | `ImportSources`, `ImportSavedList` | AND-033 | built, unproven |
| ☑ | A file over 5 MB is refused before it is sent; a listening history may be larger | `ImportsModel`, `ImportsModel+Listens` | AND-033 | `ImportsViewModelTest`: `a file that is too large or cannot be read is not sent`; `ImportsTest`: `a listening history may be larger than an export` |
| ☐ | A listening history sent as a .zip is refused with what to do | `ImportsModel+Listens` | AND-033 | not built |
| ☑ | Trakt connects in the browser and comes back, imports, and disconnects; a failed connection says so | `TraktSection` | AND-033 | `ImportsViewModelTest`: `Trakt is opened, imported from and disconnected, one at a time`; `TraktRepositoryTest`: `the page leads back to the app` |
| ☑ | Stremio's code is checked every 3 s; a dropped connection keeps waiting; a code that ended can be asked for again | `StremioHistoryImport` | AND-033 | `StremioViewModelTest`: `it asks every few seconds until the code is approved`; `ImportRepositoryTest`: `a Stremio code waits, is approved, or ends`; `ImportScreensTest`: `Stremio's code is approved in the browser, and asked for again when it failed` |
| ☑ | AniList, Last.fm and ListenBrainz ask for a username, and keep asking when it is refused | `ImportPage` | AND-033 | `ImportsViewModelTest`: `the username is asked for until its import is under way`; `ImportRepositoryTest`: `accounts, a calendar and a list each have their own door` |
| ☑ | CAT takes a calendar link or a pasted list of shows | `CATImportSheet` | AND-033 | `ImportScreensTest`: `CAT takes a link, or shows by name` |
| ☑ | An import shows its steps and is followed until it is ready; it can be cancelled while it waits, not while it works | `ImportLedger`, `ImportDetailView` | AND-033 | `ImportsTest`: `a file waits, is matched, is checked, and then there are no more steps`; `ImportRepositoryTest`: `it is read again for as long as the server works on one`; `ImportScreensTest`: `an import that waits can be canceled, and one at work cannot` |
| ☑ | The plan groups its rows, not matched first, and cuts a very long group short | `ImportDetailView` | AND-033 | `ImportViewModelTest`: `its rows are by what becomes of them, the ones that need the user first` |
| ☑ | "Find it" searches for what a row means; a guess can be unticked or changed | `ImportDetailView` | AND-033 | `ImportScreensTest`: `a plan is approved, discarded once asked, and its rows are ticked, changed and found`; `SearchViewModelTest`: `for an import's row it asks for what the row says, and a result is what it means` |
| ☑ | "Match all" goes on until nothing more is found, and stops when the catalog does not answer | `MatchAllButton` | AND-033 | `ImportViewModelTest`: `Match all asks for as long as fewer are left` |
| ☑ | Approving is one action with Undo, and is off when every row is left out | `ImportDetailView` | AND-033 | `ImportViewModelTest`: `approving says so, with the way back`; `ImportScreensTest`: `nothing is approved when every row is left out` |
| ☑ | A failed import says why and can be removed; a listening history has its own counts and its own undo | `ImportDetailView`, `ImportsModel+Listens` | AND-033 | `ImportScreensTest`: `a failed import says why and can be removed`, `listens have their own counts and their own undo` |

## Capture and approvals

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | The composer takes text, a link or up to five pictures, a tall one cut in pieces; it asks about AI sharing first, except for a link, and keeps what was typed | `CaptureComposer`, `CaptureContent` | AND-034 | `CaptureTest`, `CapturePicturesTest`, `CaptureViewModelTest`; `ImportRepositoryTest`: `a capture sends its text, its link or its pictures`; `CaptureScreenTest`: `the keyboard covers none of it, also once more lines are typed`; `maestro/capture.yaml`, `maestro/capture-pictures.yaml` |
| ☑ | A capture becomes a plan ("Add 7 · 2 need a pick"); nothing changes until it is approved | `CaptureCard` | AND-034 | `CaptureTest`: `its plan says what it adds and what needs a pick`; `CaptureScreenTest`: `captures wait on Home, and open their review`; `maestro/capture.yaml` |
| ☑ | "Waiting for you" on Home shows an agent's request with what it would change: Approve or Not this | `PlanCardView` | AND-035 | `RequestScreenTest`: `a request says who asks and what would change, and takes a yes or a no`; `RequestRepositoryTest`: `one that was refused says so, and leaves the library alone`; `maestro/requests.yaml` |
| ☑ | A request that is stale, expired or decided elsewhere says so; an applied one has Undo | `PlanModel` | AND-035 | `RequestScreenTest`: `an answered one says what became of it, and only an applied one leads to History`; `RequestRepositoryTest`: `one that ran out or was answered elsewhere says what became of it`; `maestro/requests.yaml`; `RequestsViewModelTest`: `a yes is sent once, says what was applied, and can be taken back` |

## Alerts, widgets and Now playing

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | The device is registered for alerts when signed in and forgotten on sign-out | `PushRegistrar` | AND-040 | not built |
| ☐ | Tapping an alert opens its title, request, import, channel, invite or match, also when the app was closed | `PushRegistrar`, `PushInbox` | AND-041 | not built |
| ☑ | Up Next widget: one, three or five shows, each marked from the widget | `UpNextWidget`, `MarkEpisodeWatchedIntent` | AND-043 | `FitTest`; `WidgetsShowTest`: `Up Next, small, is one show with its check`, `Up Next, large, has five shows with the episode's name and the time left`; `MarkWatchedTest`; `MarkWorkerTest`; `WidgetRepositoryTest`: `a check moves the show on at once, saves the episode, and then reads what is really next`, `a check that is not saved puts the show back and says so` |
| ☑ | Countdown, This Week, Listening and Streak widgets | `CountdownWidget`, `WeekWidget`, `ListeningWidget`, `StreakWidget` | AND-043 | `WidgetsTest` in `core/rules`; `WidgetsShowTest`; `WidgetScreenshotTest`: `nothing is dropped on the way to the launcher` |
| ☑ | Widgets refresh every hour and are emptied on sign-out | `WidgetSync`, `WidgetRefresh` | AND-042 | `WidgetUpdatesTest`: `a widget on the home screen reads every hour, when there is a network`; `WidgetRepositoryTest`: `signing out empties the widgets at once`; `WidgetsShowTest`: `nobody signed in is asked to open the app, by every widget` |
| ☐ | "Watching now…" and what a player is playing stay on the lock screen, up to three, with "Mark watched" | `NowPlayingLiveActivity`, `NowWatchingStart` | AND-086 | not built |
| ☐ | A followed match stays on the lock screen while it is on | `MatchLiveActivity` | AND-054, AND-086 | not built |

## Discover, books, manga, music and worlds

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Today: film, show and anime rows with a filter; opens from the last load offline | `DiscoverScreen`, `DiscoverModel` | AND-050 | `DiscoverScreenTest`, `DiscoverViewModelTest`: `rows from before stay when a refresh fails, which says so`; `maestro/discover.yaml` |
| ☑ | On air: the week by channel, each show's next episode where the user is, and where else it streams in the device's country; holding one offers where to watch | `OnAirView` | AND-050 | `DiscoverScreenTest`: `a channel says how many it has, when each airs where the user is, and where else it streams`, `holding a show offers where to watch it`; `DiscoverViewModelTest`: `the guide is read once with the country, and keeps what it has` |
| ☑ | Seasons: from 1970 to next year, by button and by swipe, for four kinds, with "Show more" | `SeasonBrowser` | AND-050 | `DiscoverScreenTest`: `a season says its months and how many it has, and steps by button and by swipe`; `DiscoverViewModelTest`: `the steps end where the server's seasons do`; `DiscoverTest`; `maestro/discover.yaml` |
| ☑ | The filter finding nothing offers "Ask Aaru" beside Search | `DiscoverScreen` | AND-098 | `DiscoverScreenTest`: `the filter turns the rows into what matches, and leads to search when nothing does` |
| ☑ | Books, Manga and Music pages: the shelf of that kind, then its rows; Books also has the Goodreads import and the year's figures | `KindScreen`, `KindShelf`, `BooksImport` | AND-051 | `KindPageTest`; `BooksYearTest`; `KindViewModelTest`: `books have their shelf, this year's figures, what waits and the kind's rows`; `KindScreenTest`: `the shelf comes first, opens its titles, and leads to the library on its status`, `then come the kind's rows, to be added from, and whose they are`, `without a book the import box is on the page, and once there is one behind the plus`, `music has its albums and no import, and manga says when there is none`; `maestro/kinds.yaml` |
| ☐ | The year's figures on Books open Insights | `BooksYearStrip` | AND-091 | not built |
| ☑ | Concerts of the user's artists, then those near a typed city or the place of the moment, which is never kept; tickets open in the browser | `ConcertsView`, `ApproximateLocation` | AND-052 | `maestro/concerts.yaml`; `ConcertsScreenTest`: `the user's artists come first, five of them until all are asked for`, `a concert says its day and time at the venue wherever the phone is, and tickets open outside`; `ConcertsViewModelTest`: `my location is used for this visit, and the city comes back`; `ConcertRepositoryTest`: `around the saved city no place is sent, and around the user only a rounded one` |
| ☑ | One artist's concerts, near or anywhere, after "Which one?" | `ConcertsView`, `ConcertsModel` | AND-052 | `maestro/concerts.yaml`; `ConcertsViewModelTest`: `a submitted name offers who it may be, and one picked is looked for near or anywhere` |
| ☐ | The area looked in as a circle on a map, beside the list | `ConcertsView`, `ConcertsParts` | AND-052 | not built |
| ☑ | Listens: Recent by day, and Top 20 by artist, track or album over a chosen time; an album opens when the library has it | `Listening`, `ListensModel`, `MusicView` | AND-053 | `ListensScreenTest`: `what was played stands under its days, with its artist, album and time`, `the top list ranks artists, tracks or albums over a chosen time`, `a row opens its album only when that is in the library`; `ListensViewModelTest`: `the page after begins where the last one ended, and a listen on both is there once`; `ListenRepositoryTest`: `the top twenty are asked for by the user's own days, and a year by its number there` |
| ☑ | A World is a strip on a title's page and a map with a lane per kind; Worlds lists each with "5 of 11", adds the rest, and shares a card | `WorldScreen`, `WorldMap`, `WorldsView` | AND-057 | `TitleScreenTest`: `a title that is part of a World shows its strip, which opens the map, and another shows none`; `WorldScreenTest`: `the strip says the World and how far the user is, and opens the map`, `it is read lane by lane, each under its own heading and count`, `Worlds lists each with its count and what comes next`, `the rest is what is missing, and waits while it is being planned`, `the picture says each kind with a dot for each title`; `WorldViewModelTest`: `the rest is planned once however often it is tapped, and a refusal is passed on`; `SharedPictureTest`: `the picture is kept where the app it is shared with can read it` |

## Sports

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☑ | Favorites, All and Tables, for any day up to a year either way; scores refresh while something shown is live | `SportsScreen`, `SportTablesView`, `SportsModel` | AND-054 | `maestro/sports.yaml`; `SportsScreenTest`: `the day is chosen from the strip, the calendar or by a swipe, and today is one tap away`, `tables stand by conference, say a note once, and mark the followed team`; `SportEventsTest`: `days reach a year either way from today`; `SportsViewModelTest`: `a live match is read again every minute and a half, also after one that did not come` |
| ☑ | Search follows a league, team or player, and each has its own sheet; a star on a match, 50 at most, puts it in Favorites on its day | `SportsSearchView`, `SportEntityView`, `SportPins` | AND-054 | A page instead of a sheet. `maestro/sports.yaml`; `SportRepositoryTest`: `a name is looked for among all three kinds or one of them, and each found stands once`, `a star past the fiftieth is refused, and the match stays without one`; `SportsScreenTest`: `a team has its live match, its fixtures and its results, and is followed there`, `a league and a player have their pages too`, `with nothing followed there are leagues to begin with, and a starred match still shows`; `SportsViewModelTest`: `a follow or a star made anywhere reads the day again` |
| ☑ | A match's sheet has where to watch in the chosen country, and its table or its results | `SportEventDetailView`, `SportCardResults` | AND-054 | A page instead of a sheet. `maestro/sports.yaml`; `SportsScreenTest`: `a match has its facts, its teams' pages, its star and its league's table`, `channels of the user's country come first and the others unfold by country`, `a card has its results fight by fight, or says when they come` |
| ☐ | A match is shared from its sheet | `SportEventDetailView` | AND-072 | not built |
| ☐ | Alerts for followed matches are offered once | `SportsAlertOffer` | AND-041, AND-054 | not built |

## Assistant

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | The owl opens a card over any screen or sheet; holding it starts listening | `AssistantCard`, `AssistantHost` | AND-061 | the card is built, unproven; holding the owl is AND-063 |
| ☐ | The reply arrives as it is written, with a status line, and keeps its place while scrolling | `AssistantModel`, `ChatThread` | AND-060, AND-061 | built (`ChatThreadRacesTest`, `AssistantCardTest`), unproven |
| ☐ | A chat goes on for 15 minutes, then a new one starts; a busy or lost chat recovers by itself | `ChatThread` | AND-060 | built (`ChatThreadTest`, `AssistantKeeperTest`), unproven |
| ☐ | A reply shows titles, plans, roadmaps and its sources, and what it changed with Undo | `AssistantTurnView`, `RoadmapCardView` | AND-062 | built (`TurnPartsTest`), unproven |
| ☑ | A spoken question stops by itself after a silence, 60 s at most, and its recording is deleted; replies are read aloud on the device, and mute is remembered | `VoiceRecorder`, `ReplySpeaker` | AND-063 | `VoiceKeeperTest`: `a question is heard until the quiet, sent, asked, and its answer read aloud`, `someone who talks on is sent after a minute`, `the recording is deleted before its words come back`; `DeviceVoiceTest`: `a recording is gone once it is stopped, discarded, or left by a crash`, `nothing is read when every voice needs the network`; `DisplaySettingsTest`: `answers are read aloud until muted, and the phone remembers`. Not tried with a real microphone |
| ☑ | Up to five files or photos; a long paste becomes a file | `AssistantFiles` | AND-064 | `ChatFilesKeeperTest`: `five at most, in the order they were picked, and the rest is said`; `AssistantCardTest`: `photos or files are picked, and five are all it takes`, `a whole chat pasted becomes a file and the field empties, as soon as an answer has come` |
| ☑ | Past chats can be opened, continued and deleted | `ChatHistoryViews` | AND-065 | `ChatsKeeperTest`: `a chat opens in the card with its turns, and the next question goes on with it`, `deleting the chat in the card empties it, and deleting another does not`; `ChatsTest`: `the card shows them in place of its chat, and a tap opens one`, `one is deleted only after the user says so again` |

## Friends, sharing, profile and the Board

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | Friends are asked by exact handle; accept, decline, cancel, remove, block and unblock | `FriendsView`, `SocialModel` | AND-071 | not built |
| ☐ | Lately: two weeks of friends' activity, with six reactions | `FriendsView` | AND-071, AND-076 | not built |
| ☐ | An invite link works once, can name a title, and can be withdrawn; opened signed out it waits for sign-in | `InviteSheet`, `InviteLink` | AND-070, AND-072 | opening one is built, also after sign-in (`LinkDoorTest`, `InviteViewModelTest`, `LinkPagesTest`); making and withdrawing one is not |
| ☐ | A share link shows what was shared, signed in or not; "Add to my Aaru" waits for sign-in; only friends see the note | `SharePreviewView`, `SharedLink`, `ShareComposerSheet` | AND-070, AND-072 | opening one is built, with sign-in first (`LinkDoorTest`, `ShareViewModelTest`, `LinkPagesTest`); making one is not |
| ☐ | A shared roadmap opens in the app, can be tracked, and can be reported | `SharedRoadmapView` | AND-072b | not built |
| ☐ | Recommend a title with a note; the friend adds or dismisses it | `RecommendViews` | AND-073 | not built |
| ☐ | Profile with photo, figures and up to 10 ordered favorites per kind; a friend's profile can be reported | `ProfileView`, `FavoritesEditor`, `FriendProfileView` | AND-074 | not built |
| ☐ | The Board, friends only: Recent and Top, posts about a title with a rating and a spoiler mark | `BoardView`, `PostComposer` | AND-075 | not built (rule ported: `BoardRulesTest`) |
| ☐ | Comments one level deep, edited and deleted; a deleted one with replies stays as a blank | `CommentThread`, `PostScreen` | AND-075 | not built (rule ported: `BoardRulesTest`) |
| ☐ | Spoilers are covered until tapped; a post, comment or person can be reported | `PostRow`, `ReportPostSheet`, `CommentSafety` | AND-075 | not built |

## Groups

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | Groups list with unread and mention marks; the mentions also count on Explore | `GroupsScreen`, `GroupLists`, `ExploreBar` | AND-081 | not built |
| ☐ | Create, rename, delete and leave; an owner hands over first; only friends are invited | `GroupSheets`, `InviteFriendsSheet` | AND-081 | not built |
| ☐ | Every channel says it is not end-to-end encrypted | `ChannelHeader` | AND-081 | not built |
| ☐ | A message shows as sending; a failed one offers Retry or Discard; refused text goes back to the field | `ChannelModel` | AND-082 | not built |
| ☐ | Edit, delete and report a message; a "New" line and "Jump to present" | `ChannelView`, `MessageRow` | AND-082 | not built |
| ☐ | Live while the app is open; it reconnects after 1 to 30 s and catches up; without a connection it asks every 30 s | `RealtimeClient`, `ChannelModel` | AND-080 | not built |
| ☐ | `@aaru` answers in the group | `AgentViews`, `ChannelModel+Agent` | AND-083 | not built |
| ☐ | A title's channel covers spoilers past what each member has watched | `TitleChannelHeader`, `SpoilerChoice` | AND-084 | not built |
| ☐ | A watch party counts down together, ends with each member's own mark, and each can undo it | `WatchPanel`, `WatchPartyModel` | AND-085 | not built |

## Progress, Settings and Plus

| ☐ | Behaviour | iPhone source | Id | Proof |
|---|---|---|---|---|
| ☐ | Level, streak and badges; an unlock is said once; friends' board only for those who join | `AchievementsView`, `UnlockToast`, `LeaderboardSection` | AND-090 | not built (rule ported: `StreakTest`) |
| ☐ | Insights by week, month, year or all time, compared with the time before | `InsightsView`, `StatsPanel` | AND-091 | not built |
| ☐ | Listening under Insights' numbers: listens, hours and the top five, with the way to Listens | `MusicInsights` | AND-091 | not built |
| ☐ | Recap as a story of cards, with an image to share | `RecapView`, `RecapShareCard` | AND-092 | not built |
| ☐ | A review is asked for only after several good days, and rarely | `ReviewPrompter` | AND-095 | not built |
| ☐ | Account: name, handle, photo, sign-in methods, appearance | `AccountPage`, `ProfileEditor` | AND-093 | not built |
| ☐ | Friends & privacy: share the library with friends, concert city, sports country | `SettingsView` | AND-093 | not built |
| ☐ | Notifications: a switch per kind; asks the system first and says when it was refused | `NotificationsPage` | AND-040, AND-093 | not built |
| ☐ | Connections: agents, the Stremio addon, MyAnimeList, music scrobblers, the browser extension; a secret is shown once | `ConnectionsPage`, `ConnectionSetupView`, `MALSection`, `MusicSection` | AND-093 | not built |
| ☑ | Your data has the AI sharing switch, with what is sent and to whom; it shows an answer given on another device, and one that was not saved goes back and says why | `DataPage`, `AISharingPage` | AND-093 | `SharingViewModelTest`, `SharingScreenTest`; `StandingRepositoryTest`: `another look brings an answer given elsewhere, and a failed one keeps the last`, `a look from before a no does not bring the yes back`, `an answer counts also when its screen was left before the server had it`; `maestro/ai-sharing.yaml` |
| ☐ | Your data: export as JSON or CSV, delete all chats; About with credits | `DataPage`, `AboutView` | AND-093 | the export (AND-016) and deleting all chats (AND-065) are built, About is not |
| ☐ | Aaru Plus: buy, restore and manage; no section when there is nothing to sell | `PlusPaywall`, `PlusModel` | AND-094 | not built |

## Differences on purpose, and out of scope

| Difference | Decided in |
|---|---|
| The email code opens no link in the app | `PLAN.md` §8, AND-012 |
| The first run has the still owl, not the 3D one | `PLAN.md` §8, AND-096 |
| Search is a screen, not a sheet | `PLAN.md` §8, AND-022 |
| A season's kinds are chips, and only its name slides in, not the grid | `PLAN.md` §8, AND-050 |
| The library grid and Discover's filter draw what shows instead of adding 20 titles at a time | `PLAN.md` §8, AND-023 and AND-050 |
| An episode that has not aired cannot be marked in the calendar; the iPhone's rows allow it, its episode sheet does not | `PLAN.md` §8, AND-031 |
| Removing a title and changing a list lead to History instead of offering Undo, because the API names no action for them | `PLAN.md` §8, AND-024 and AND-032 |
| Settings holds only Import, Your data and Account until the rest of it is built | `PLAN.md` §8, AND-016, AND-026 and AND-033 |
| The JSON export is saved as the server wrote it, so what this version does not know is kept; the iPhone writes it again, indented | `Exports.kt`, AND-016 |
| No second try of a dropped GET in our code: OkHttp does it. System backups are off | `PLAN.md` §2 |
| Colours come from Aaru's tokens, not from the wallpaper | `PLAN.md` §5 |
| Widgets take any size, so what fits decides how much they show; none is on the lock screen. In the week an episode reads "S2E8", or "E28" on a narrow phone, and what was watched is grey, not faded | `DESIGN.md` §16, AND-043 |
| Now playing is an ongoing notification, where the iPhone has a Live Activity | `PLAN.md` §7 S5 and §8, AND-086 |
| A change needs the network, on both: nothing is queued offline | `PLAN.md` §5 |
| No screen for pinned shelves, on any client | `PLAN.md` §8, AND-032 |
| Not on the iPhone either, so not here: the Composer, direct messages, friends' stories, Shortcuts | `PLAN.md` §5 |
| Web only: the landing page, `/privacy`, `/terms`, agent consent, connecting the extension | `PLAN.md` §5 |
| Mac only: the menu bar and the Settings window | `AaruCommands.swift`, `SettingsWindow.swift` |
| Android only: Wear OS and TV | `PLAN.md` §8, M10 and M11 |
