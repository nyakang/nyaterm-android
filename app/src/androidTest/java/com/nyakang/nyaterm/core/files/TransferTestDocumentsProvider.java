package com.nyakang.nyaterm.core.files;

import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsProvider;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;

/** Test APK only. Java keeps its separate provider process independent of target-app Kotlin jars. */
public final class TransferTestDocumentsProvider extends DocumentsProvider {
    private static final String AUTHORITY = "com.nyakang.nyaterm.transfer.tests.documents";
    private static final String[] COLUMNS = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_SIZE, Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS
    };

    private File file(String id) {
        if (id.contains("/") || id.equals(".") || id.equals("..")) throw new IllegalArgumentException(id);
        File root = new File(getContext().getCacheDir(), "transfer-documents");
        root.mkdirs();
        return new File(root, id);
    }

    @Override public boolean onCreate() {
        String ownPackage = getContext().getPackageName();
        String target = ownPackage.substring(0, ownPackage.length() - ".test".length());
        getContext().grantUriPermission(target, Uri.parse("content://" + AUTHORITY + "/"),
            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        return true;
    }

    @Override public Cursor queryRoots(String[] projection) {
        return new MatrixCursor(projection != null ? projection : new String[]{"root_id"});
    }

    @Override public Cursor queryChildDocuments(String parent, String[] projection, String order) {
        return new MatrixCursor(projection != null ? projection : COLUMNS);
    }

    @Override public Cursor queryDocument(String id, String[] projection) throws FileNotFoundException {
        File file = file(id);
        if (!file.exists()) throw new FileNotFoundException(id);
        String[] selected = projection != null ? projection : COLUMNS;
        MatrixCursor cursor = new MatrixCursor(selected);
        Object[] row = new Object[selected.length];
        for (int i = 0; i < selected.length; i++) {
            switch (selected[i]) {
                case Document.COLUMN_DOCUMENT_ID: row[i] = id; break;
                case Document.COLUMN_DISPLAY_NAME: row[i] = file.getName(); break;
                case Document.COLUMN_MIME_TYPE: row[i] = "application/octet-stream"; break;
                case Document.COLUMN_SIZE: row[i] = id.startsWith("slow-") ? 4L * 1024 * 1024 : file.length(); break;
                case Document.COLUMN_FLAGS: row[i] = Document.FLAG_SUPPORTS_DELETE | Document.FLAG_SUPPORTS_WRITE | Document.FLAG_SUPPORTS_RENAME; break;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override public String createDocument(String parent, String type, String name) throws FileNotFoundException {
        try {
            if (!file(name).createNewFile()) throw new IOException("already exists");
        } catch (IOException error) { throw new FileNotFoundException(error.getMessage()); }
        String ownPackage = getContext().getPackageName();
        getContext().grantUriPermission(ownPackage.substring(0, ownPackage.length() - ".test".length()),
            DocumentsContract.buildDocumentUri(AUTHORITY, name),
            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        return name;
    }

    @Override public String renameDocument(String id, String name) throws FileNotFoundException {
        if (!file(id).renameTo(file(name))) throw new FileNotFoundException(id);
        return name;
    }

    @Override public void deleteDocument(String id) throws FileNotFoundException {
        if (id.startsWith("refuse-delete-")) throw new UnsupportedOperationException("test provider refuses deletion");
        File file = file(id);
        if (!file.exists()) throw new FileNotFoundException(id);
        if (!file.delete()) throw new IllegalStateException("could not delete " + id);
    }

    @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal signal) throws FileNotFoundException {
        if (mode.contains("w") && id.startsWith("refuse-write-")) throw new FileNotFoundException("test provider refuses write");
        if (mode.equals("r") && id.startsWith("slow-")) {
            try {
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createReliablePipe();
                new Thread(() -> {
                    try (OutputStream output = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                        byte[] bytes = new byte[64 * 1024];
                        Arrays.fill(bytes, (byte) 42);
                        for (int i = 0; i < 64; i++) {
                            Thread.sleep(50);
                            output.write(bytes);
                        }
                    } catch (IOException | InterruptedException ignored) { /* Reader canceled. */ }
                }).start();
                return pipe[0];
            } catch (IOException error) { throw new FileNotFoundException(error.getMessage()); }
        }
        // Deliberately honor nontruncating "w" to catch regressions from the required "wt" mode.
        int flags = mode.equals("w") ? ParcelFileDescriptor.MODE_WRITE_ONLY : ParcelFileDescriptor.parseMode(mode);
        return ParcelFileDescriptor.open(file(id), flags);
    }
}
