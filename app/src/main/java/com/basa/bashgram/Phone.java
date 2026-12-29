package com.basa.bashgram;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;

import androidx.wear.remote.interactions.RemoteActivityHelper;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Otvara link u pregledniku uparenog telefona. */
final class Phone {
    interface Done {
        void result(boolean ok);
    }

    private static final Executor WORKER = Executors.newSingleThreadExecutor();

    private Phone() {}

    static void open(Activity activity, String url, Done done) {
        try {
            Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE);
            ListenableFuture<Void> sent = new RemoteActivityHelper(activity.getApplicationContext(), WORKER)
                    .startRemoteActivity(view, null);
            sent.addListener(() -> {
                boolean ok;
                try {
                    sent.get();
                    ok = true;
                } catch (Exception e) {
                    ok = false;
                }
                if (!activity.isDestroyed()) done.result(ok);
            }, activity.getMainExecutor());
        } catch (RuntimeException e) {
            done.result(false);
        }
    }
}
