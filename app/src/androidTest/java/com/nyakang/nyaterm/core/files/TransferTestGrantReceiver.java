package com.nyakang.nyaterm.core.files;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

/** Explicit test-only bootstrap, playing the URI-grant role normally performed by the picker. */
public final class TransferTestGrantReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String ownPackage = context.getPackageName();
        String target = ownPackage.substring(0, ownPackage.length() - ".test".length());
        context.grantUriPermission(target, Uri.parse("content://com.nyakang.nyaterm.transfer.tests.documents/"),
            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        setResultCode(Activity.RESULT_OK);
    }
}
