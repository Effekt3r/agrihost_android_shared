# PhotoCaptureLog keeps each PhotoPlacement as Gson JSON in prefs: its field names are the stored keys,
# and a record written before an app update is read after it.
-keep class za.co.mjrsolutions.shared.files.photos.PhotoPlacement { <init>(); <fields>; }
