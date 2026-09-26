package com.nyakang.nyaterm.hyperosbridge;

import static org.junit.Assert.assertNull;

import android.app.Notification;
import org.junit.Test;

public class TransferNotificationContractTest {
    @Test
    public void rejectsOtherPackages() {
        Notification notification = new Notification();
        assertNull(TransferNotificationContract.parse("com.example.other", notification));
    }

    @Test
    public void rejectsMissingBridgeMetadata() {
        Notification notification = new Notification();
        assertNull(TransferNotificationContract.parse(
                TransferNotificationContract.SOURCE_PACKAGE,
                notification
        ));
    }
}
