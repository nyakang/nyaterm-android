package com.nyakang.nyaterm.hyperosbridge;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/**
 * Small information surface for the optional HyperOS bridge APK.
 */
public final class BridgeInfoActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        TextView text = new TextView(this);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        text.setPadding(padding, padding, padding, padding);
        text.setText(
            "NyaTerm HyperOS Bridge\n\n" +
            "LSPosed adapter for NyaTerm file-transfer notifications on HyperOS 3. " +
            "It hooks SystemUI's MiuiBaseNotifUtil notification conversion path and only " +
            "accepts NyaTerm's versioned file-transfer metadata. NyaTerm itself continues " +
            "to use standard Android progress notifications.\n\n" +
            "Enable this module for the System UI scope in LSPosed, then restart System UI. " +
            "If the target HyperOS build does not expose the supported notification hook, " +
            "the bridge fails open and leaves the standard notification unchanged."
        );
        setContentView(text);
    }
}
