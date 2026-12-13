# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Young Filipino travelers and backpackers who take domestic trips (Batanes, Siargao, Palawan, Banaue, Bohol, Iloilo, Davao and similar) and decide where to go next largely through what peers have posted. They open the app to browse recent trip stories, post their own trip update, comment on someone else's trip, and look at a fellow traveler's history.

## Product Purpose

TripTala is a travel-and-adventure sharing app: users share travel experiences, discover destinations, and connect with other travelers. It is a course project (the brief cites TripAdvisor, Couchsurfing and Polarsteps as examples), graded on design and working functionality.

Success: a classmate or instructor picking up the phone understands within seconds that this is a place for real trip stories from local travelers, can post one, and can follow a story into its comments and its author's profile.

## Positioning

Peer trip stories about Philippine destinations, told by local travelers, rather than ratings-driven reviews or booking listings. The unit of content is a personal trip story ("We caught the sunrise above the rice terraces in Banaue"), and the unit of identity is a traveler's history of places visited.

## Operating Context

Four core screens, defined by the existing lo-fi wireframe (Figma: https://www.figma.com/design/pvMv0PYy9HF3MAovsl9of8/TripTala?node-id=0-1):

1. **Home Feed**: recent trip stories, newest first; each card shows author, relative time, story text, optional trip photo, likes and comment counts.
2. **Create a Post**: "Posting as you", travel story text field, optional photo/video, Post action.
3. **Post Details**: the full post, comment thread, and a comment composer pinned to the bottom.
4. **Traveler Profile**: name and avatar, travel history (place + province), and the traveler's most recent post.

Navigation: top bar with menu, search and plus (create); bottom bar Feed, Inbox, You. Post Details is reached from a feed or profile card. Also: Sign In, Create Account, pick a username, Inbox, Settings (screen list: `CONVENTIONS.md` section 2).

## Capabilities and Constraints

- Stack: Android Studio, Kotlin, XML layouts (not Compose), Firebase Firestore. minSdk 24.
- Firestore collections required by the brief: `tbl_users` (user_id, name, profile_picture URL, travel_history array), `tbl_posts` (post_id, user_id, content, image_url, timestamp, likes_count, comments_count), `tbl_comments` (comment_id, post_id, user_id, content, timestamp). The full schema with approved additions is in `CONVENTIONS.md` section 6.
- **Destination per post (decided 2026-11-14):** every post has a destination picked from a fixed, searchable in-app table of Philippine destinations (place, province, island group: Luzon / Visayas / Mindanao). No free text. `tbl_posts` stores the place reference on top of the brief's required fields. Destinations are shown by full place name (BANAUE, SIARGAO, EL NIDO); no invented three-letter codes.
- **Posting stamps the pass (decided 2026-11-14):** saving a post adds its place to the author's `tbl_users.travel_history` (one stamp per place, however many posts). A traveler's stamps always match what they have shared.
- **Navigation (decided 2026-12-13):** bottom bar Feed · Inbox · You, no Post tab; create is the plus in the top bar. On scroll down, search merges into the plus and the bar collapses to a home button bottom-left.
- Firebase Auth: email or username with password, and Google (decided 2026-12-13).
- Optional brief features not yet in scope: itineraries, reviews, community forums.
- Workflow (2026-12-13): the design reference is the claude.ai canvas; the app is rebuilt screen by screen in lab order.

## Brand Commitments

- Name: **TripTala**.
- The user asked for a "clean and modern" feel.
- **Main logo (decided 2026-11-14): the Tilted Pass.** An upright boarding pass tilted about -12°, with side notches, a dashed tear line and a four-point star cut through it ("tala" is Filipino for star). `tt_logo_red` with a sun-yellow star, white on the sail in the sign-in art. It is the splash mark and the basis for the app icon.
- Prior concepts exist as input, not decisions (https://claude.ai/artifact/3wsRMBGi4i7YQq2PnmVvjN): A Ocean Teal, B Warm Editorial, C Island Bright. A is closest to the stated preference; no direction is chosen.

## Evidence on Hand

- Mock users: `mock-data/users.json` (30 users, `user_001`..`user_030`, Filipino names, pravatar profile URLs, travel histories of Philippine destinations).
- Wireframe sample copy (Anex Serrog, Mia Reyes, Luis Cruz; Banaue, Siargao, El Nido).
- No real trip photography, logo, or brand assets exist. Any imagery used in concepts is illustrative and must be labeled as such; no invented user counts, ratings, or partnerships.

## Product Principles

1. **The story leads.** A trip post is a personal account first; counts and chrome stay secondary to the words and the photo.
2. **Places are first-class.** Destinations and provinces are the connective tissue between posts and profiles; make them recognizable and scannable.
3. **Peers, not platforms.** It should feel like travelers talking to travelers, not a booking site or a ratings engine.
4. **Native and effortless.** Familiar Android patterns for posting, commenting and navigating; nothing to learn.

## Accessibility & Inclusion

No product-specific requirement established beyond standard Android accessibility (touch targets, contrast, TalkBack labels, font scaling).
