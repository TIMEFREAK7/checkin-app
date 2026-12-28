package com.timefreak7.checkin;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** The folder shared with the planner, picked once with Android's own picker. No storage permission. */
final class Folder {
    static final int RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    static final String PRIVATE = "Planner-backup.json"; // the planner's backup: this app is online, so it stays out of that folder

    static Uri tree(Context c) {
        String s = Sync.prefs(c).getString("tree", null);
        return s == null ? null : Uri.parse(s);
    }

    static boolean allowed(Context c, Uri tree) {
        for (UriPermission p : c.getContentResolver().getPersistedUriPermissions())
            if (p.getUri().equals(tree) && p.isReadPermission() && p.isWritePermission()) return true;
        return false;
    }

    /** Keeps the picked folder. Returns what is wrong with it, or null. */
    static String pick(Context c, Uri tree) {
        ContentResolver cr = c.getContentResolver();
        Uri old = tree(c);
        try {
            cr.takePersistableUriPermission(tree, RW);
            if (find(cr, tree, PRIVATE) != null) {
                if (!tree.equals(old)) cr.releasePersistableUriPermission(tree, RW);
                return "That folder holds the planner's private backup. Pick another one.";
            }
        } catch (Exception e) {
            return "Android didn't allow that folder. Pick another one.";
        }
        Sync.prefs(c).edit().putString("tree", tree.toString()).commit();
        if (old != null && !old.equals(tree)) try { cr.releasePersistableUriPermission(old, RW); } catch (SecurityException ignored) {}
        return null;
    }

    private static Uri root(Uri tree) { return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); }

    private static Uri find(ContentResolver cr, Uri tree, String name) throws Exception {
        String[] cols = { DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME };
        try (Cursor q = cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)), cols, null, null, null)) {
            if (q == null) throw new Exception("the folder can't be read");
            while (q.moveToNext()) if (name.equals(q.getString(1))) return DocumentsContract.buildDocumentUriUsingTree(tree, q.getString(0));
        }
        return null;
    }

    /** null when the file isn't there. */
    static String read(Context c, Uri tree, String name) throws Exception {
        ContentResolver cr = c.getContentResolver();
        Uri f = find(cr, tree, name);
        if (f == null) return null;
        try (InputStream in = cr.openInputStream(f)) {
            if (in == null) throw new Exception(name + " can't be read");
            return text(in);
        }
    }

    /** The whole new file first, then the swap, so the planner never reads half a file. */
    static void write(Context c, Uri tree, String name, String text) throws Exception {
        ContentResolver cr = c.getContentResolver();
        String part = name + ".part";
        Uri p = find(cr, tree, part);
        if (p == null) p = DocumentsContract.createDocument(cr, root(tree), "application/octet-stream", part);
        if (p == null) throw new Exception("no file can be made in the folder");
        try (OutputStream out = cr.openOutputStream(p, "wt")) {
            if (out == null) throw new Exception(part + " can't be opened");
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        Uri old = find(cr, tree, name);
        if (old != null) DocumentsContract.deleteDocument(cr, old);
        if (DocumentsContract.renameDocument(cr, p, name) == null) throw new Exception(name + " can't be renamed");
    }

    static String text(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] b = new byte[16 * 1024];
        for (int n; (n = in.read(b)) > 0; ) all.write(b, 0, n);
        return all.toString("UTF-8");
    }
}
