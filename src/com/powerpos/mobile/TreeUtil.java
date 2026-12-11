package com.powerpos.mobile;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class TreeUtil {
    static class Doc {
        Uri uri;
        String name = "";
        String folder = "";
    }

    private TreeUtil() { }

    static String nameOf(Context context, Uri uri) {
        if (uri == null) return "";
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                String value = cursor.getString(0);
                return value == null ? "" : value;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        String path = uri.getLastPathSegment();
        return path == null ? "" : path;
    }

    static List<Doc> listTree(Context context, Uri treeUri) {
        List<Doc> result = new ArrayList<Doc>();
        if (treeUri == null) return result;
        String rootId = DocumentsContract.getTreeDocumentId(treeUri);
        String rootName = "";
        try {
            Uri rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootId);
            rootName = nameOf(context, rootUri);
        } catch (Exception ignored) { }
        collect(context, treeUri, rootId, "", rootName, result, 0);
        return result;
    }

    private static void collect(Context context, Uri tree, String parentId, String folder,
                                String rootName, List<Doc> out, int depth) {
        if (depth > 6) return;
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId);
        Cursor cursor = null;
        try {
            ContentResolver resolver = context.getContentResolver();
            cursor = resolver.query(children, new String[] {
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE
            }, null, null, null);
            if (cursor == null) return;
            while (cursor.moveToNext()) {
                String id = cursor.getString(0);
                String name = cursor.getString(1);
                String mime = cursor.getString(2);
                if (id == null || name == null) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    String nextFolder = folder;
                    if (nextFolder.length() == 0) nextFolder = name;
                    collect(context, tree, id, nextFolder, rootName, out, depth + 1);
                } else if (name.toLowerCase(Locale.US).endsWith(".jpg") || name.toLowerCase(Locale.US).endsWith(".jpeg")) {
                    Doc doc = new Doc();
                    doc.uri = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                    doc.name = name;
                    doc.folder = folder.length() == 0 ? rootName : folder;
                    out.add(doc);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
    }
}
