# TripTala

A travel-story sharing app for Android, centered on destinations in the Philippines. Travelers share trip stories, and each place they post about becomes a stamp on their pass.

TripTala is a course project and is still being built, screen by screen.

## Status

| Feature | State |
|---|---|
| Sign in with email or username | Built |
| Sign in with Google | Built |
| Create account, with live username and password checks | Built |
| Pick a username on first sign-in | Built |
| Home feed with island filters and "Load more" | Built |
| Write a trip story and tag its destination | Built |
| Story page with likes, comments and replies | Built |
| Edit and delete your own stories and comments | Built |
| Traveler profile with stamps and stories | Built |
| Instant likes, and clear pop-up messages for results and errors | Built |
| New-stamp moment when you post about a new place | Built |
| Menu with your pass, your stories, settings and sign out | Built |
| Settings: change your name, username, mobile number, email (by verification link) and password | Built |
| Mention travelers with `@username` in stories, comments and replies | Built |
| Inbox for comments, replies and mentions, with an unread count | Built |
| Bottom bar for the feed, inbox and your pass | Built |
| Search stories by place, traveler or words | Built |
| App icon | Built |
| Edit profile and menu buttons on your own profile | Built |
| Photos on stories, shown as postcards on the feed and story page | Built |
| Profile picture (add, change or remove it in Settings, shown on every avatar) | Built |
| Cover photo | Planned |

## Built with

- Kotlin with XML layouts
- Material Components
- Firebase Authentication and Cloud Firestore
- Cloudinary (unsigned uploads) for story photos, shown with Glide
- Credential Manager for Google sign-in
- Minimum SDK 24 (Android 7.0), target SDK 37

## Getting started

You need Android Studio and your own Firebase project.

1. Clone the repository and open it in Android Studio.
2. In the Firebase console, add an Android app with the package name `com.example.salim_handson`.
3. Download `google-services.json` and put it in `app/`. It is not included in this repository.
4. Under Authentication, enable the Email/Password and Google providers.
5. Add your debug SHA-1 and SHA-256 fingerprints to the Android app, then download `google-services.json` again. Google sign-in needs this.
6. Create a Cloud Firestore database and paste `firebase/firestore.rules` into its Rules tab.
7. Run the app on an emulator or a device.
8. For photos, create a free Cloudinary account and an unsigned upload preset (images only), then put your cloud name and preset name in `cloudinary_cloud_name` and `cloudinary_upload_preset` in `app/src/main/res/values/strings.xml`. Never put the API secret in the app.
9. The first time you use an island filter on the feed, Firestore needs a composite index. Create it from the link in the Logcat error.

## Project layout

| Path | Contents |
|---|---|
| `app/src/main/java/com/example/salim_handson/` | Screens and helpers |
| `app/src/main/res/` | Layouts, drawables, fonts and strings |
| `firebase/` | Firestore and Storage security rules |
| `design/` | Product notes, design direction and screen exports |

## Design

The look is called The Stamped Pass: a boarding pass at a Philippine beach, with a separate ink color for places in Luzon, Visayas and Mindanao.
