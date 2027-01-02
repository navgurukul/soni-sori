package org.navgurukul.progress;

import android.annotation.SuppressLint;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lets NavGurukul's apps on one phone show each other's progress: two numbers, how much is done and out of how much.
 * No server, no login, and the numbers stay on the phone.
 *
 * An app calls {@link #save} when the learner leaves it, and lists this class in its manifest as a provider with the
 * authority "(its application id).progress". Another app calls {@link #read}, off the main thread, and names the first
 * app's package under "queries" in its own manifest.
 *
 * Only our own apps get an answer: each caller's signing certificate is checked against {@link #TRUSTED}. The apps do
 * not need to share a signing key.
 *
 * This file is the same in every app's repo. Change it in all of them, and only ever add columns: apps update at
 * different times, so an old reader must still understand a new app.
 */
public class SharedProgress extends ContentProvider {
    private static final String DONE = "done";
    private static final String TOTAL = "total";
    private static final String PREFS = "shared_progress";

    /** Who may read: application id, and the SHA-256 of the certificates it is signed with (from its assetlinks.json). */
    private static final Map<String, List<String>> TRUSTED = new HashMap<>();
    static {
        TRUSTED.put("org.merakilearn", Collections.singletonList( // NeuGo Academy
            "D5528CAC207EA3FF8B26AB9B2B34A6BA7FA46520FCB5578CA2696B05F17E0E9B"));
        TRUSTED.put("org.navgurukul.wordpower", Arrays.asList(
            "916A611A33538994457EF1C0A24E3E27418A576F5B4748ACDED1EAAF2F95AC08",
            "64A36A9E75685CCEA506679E64E41AE6AC9532F699676EA0C00A2C2B113BB3A4",
            "378870314993ECB433D1A52284783775654567E2655DC2434BCD850FB37E00ED"));
        TRUSTED.put("org.navgurukul.grammarpower", Arrays.asList(
            "325C8D2980E2B20B569693E988A421A6531EBA15FF90A548C74ACE0EB0214F3D",
            "7D1DEB4206703F69E9ADEE992D6AEE03D7F9997AA25D6DCD53AE0CA1FAE39910",
            "BAF9ADD418E96C44770D2115126DE344ABBFDD738CDB2449F65E58C19D7A50ED"));
    }

    /** An app's progress. */
    public static final class Summary {
        public final int done;
        public final int total;

        public Summary(int done, int total) {
            this.total = Math.max(total, 0);
            this.done = Math.max(0, Math.min(done, this.total));
        }

        /** 0 to 100. Shows 100 only when everything is done. */
        public int percent() { return total == 0 ? 0 : (int) (done * 100L / total); }
    }

    /** Keeps this app's progress for the others to read. Nothing is kept while {@code total} is not known yet. */
    public static void save(Context context, int done, int total) {
        if (total <= 0) return;
        prefs(context).edit().putInt(DONE, done).putInt(TOTAL, total).apply();
    }

    /**
     * The progress of the app {@code packageName}, or null when it is not on this phone, is too old to share, has not been
     * opened since it could, or does not trust this app. It may start the other app, so call it off the main thread.
     */
    public static Summary read(Context context, String packageName) {
        Uri uri = Uri.parse("content://" + packageName + ".progress");
        try (Cursor c = context.getContentResolver().query(uri, null, null, null, null)) {
            if (c == null || !c.moveToFirst()) return null;
            Summary s = new Summary(c.getInt(c.getColumnIndexOrThrow(DONE)), c.getInt(c.getColumnIndexOrThrow(TOTAL)));
            return s.total == 0 ? null : s;
        } catch (RuntimeException e) {
            return null; // the other app refused, crashed or sent something else: show the card without progress
        }
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        Context context = getContext();
        if (context == null || !trusted(context, getCallingPackage())) throw new SecurityException("Not a NavGurukul app");
        MatrixCursor cursor = new MatrixCursor(new String[] {DONE, TOTAL});
        SharedPreferences saved = prefs(context);
        if (saved.contains(TOTAL)) cursor.addRow(new Object[] {saved.getInt(DONE, 0), saved.getInt(TOTAL, 0)});
        return cursor;
    }

    /** True for our apps, and for any app signed with this app's own key (which is how builds on one laptop are tested). */
    static boolean trusted(Context context, String caller) {
        if (caller == null) return false;
        PackageManager pm = context.getPackageManager();
        if (pm.checkSignatures(context.getPackageName(), caller) == PackageManager.SIGNATURE_MATCH) return true;
        List<String> known = TRUSTED.get(caller);
        return known != null && signedWith(pm, caller, known);
    }

    // The older call on purpose: one way that works on every Android version we support.
    @SuppressLint("PackageManagerGetSignatures")
    @SuppressWarnings("deprecation")
    static boolean signedWith(PackageManager pm, String packageName, List<String> known) {
        try {
            PackageInfo info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES);
            if (info.signatures == null || info.signatures.length == 0) return false;
            for (Signature s : info.signatures) if (!known.contains(sha256(s.toByteArray()))) return false;
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    static String sha256(byte[] bytes) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) hex.append(String.format(Locale.ROOT, "%02X", b));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // Read only.
    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
}
