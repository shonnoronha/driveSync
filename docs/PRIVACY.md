# Privacy policy

Drive Sync copies folders you choose between your phone and your own Google Drive. That is all it does with your
data.

## What the app does not do
- No analytics, tracking, ads or crash reporting.
- No servers of its own: your files and account details never go anywhere except your phone and Google Drive.
- It does not sell, share or look at your files.

## What the app accesses
- **Folders you pick** on your phone (through Android's folder picker). It cannot see other folders.
- **Google Drive**, with the permission you grant:
  - by default `drive.file`: only the files and folders the app itself creates or opens, inside a folder called
    "Drive Sync";
  - only if you turn on **Full Drive access** in your own build: the `drive` permission, used only to read the
    folders inside "Drive Sync", so files you add there from the Drive website also sync.
- **Your Google account email**, to show which account is signed in.

## What is stored on your phone
- A small database with the list of synced folders, what each file looked like at the last sync (names, sizes,
  checksums, Drive ids), the sync history used by Rewind, and the activity log. It never contains file contents.
- Your settings.
- Sign-in tokens are kept by Google Play services, not by the app.
- The database is excluded from Android backups.

## Sharing
Nothing is shared unless you do it: the activity log can be shared from the Activity screen, and file and folder
names are hidden by default when you do.

## Deleting your data
- **Sign out** in Settings removes the app's database, settings and Google access from the phone.
- Uninstalling the app removes everything it stored on the phone.
- Your files on the phone and on Google Drive are yours and are never deleted by signing out or uninstalling. You
  can also remove the app's access at any time in your Google Account under "Third-party apps & services".

## Contact
Questions about privacy: open an issue on the project's GitHub page.
