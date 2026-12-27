package dev.droptv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Button;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Consumer;

/** Retained across rotation. No Activity, dialog or package contents are retained here. */
final class Selection {
    private final String action;
    private final List<Uri> documents = new ArrayList<>();
    private final List<String> ids = new ArrayList<>();
    private String[] labels;
    private boolean[] selected;

    Selection(String action, ClipData files) {
        this.action = action;
        if (files == null) return;
        LinkedHashSet<Uri> unique = new LinkedHashSet<>();
        for (int i = 0; i < files.getItemCount(); i++) {
            Uri uri = files.getItemAt(i).getUri();
            if (uri != null && "content".equals(uri.getScheme())) unique.add(uri);
        }
        documents.addAll(unique);
    }

    // Called off the UI thread. A slow provider can finish after a rotation.
    synchronized void load(Context context) {
        if (labels != null) return;
        List<String> names = new ArrayList<>();
        if (TransferService.APPS.equals(action)) {
            for (PhoneApps app : PhoneApps.available(context)) {
                ids.add(app.id);
                names.add(app.title);
            }
        } else {
            for (Uri uri : documents) {
                try {
                    names.add(new Documents(context.getContentResolver(), uri).name);
                } catch (IOException | RuntimeException e) {
                    names.add("Unavailable • " + uri.getLastPathSegment());
                }
            }
        }
        labels = names.toArray(new String[0]);
        selected = new boolean[labels.length];
        if (!documents.isEmpty()) Arrays.fill(selected, true);
    }

    AlertDialog review(Activity activity, Consumer<Intent> start) {
        boolean phone = TransferService.APPS.equals(action);
        int title = phone ? R.string.phone_apps : TransferService.SEND.equals(action)
                ? R.string.review_files : R.string.review_packages;
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(title).setNegativeButton(R.string.cancel, null);
        if (labels.length == 0) {
            return builder.setMessage(phone ? "No launcher apps found on this phone."
                    : "Select files from the Android file picker.").show();
        }
        if (phone) {
            android.widget.TextView header = new android.widget.TextView(activity);
            int pad = Math.round(22 * activity.getResources().getDisplayMetrics().density);
            header.setPadding(pad, pad, pad, pad / 2);
            header.setText(activity.getString(title) + "\n" + activity.getString(R.string.app_warning));
            builder.setCustomTitle(header);
        }
        AlertDialog dialog = builder.setMultiChoiceItems(labels, selected, (d, i, checked) -> {
            selected[i] = checked;
            update((AlertDialog) d);
        }).setPositiveButton(R.string.send, (d, which) -> start.accept(request(activity))).show();
        update(dialog);
        return dialog;
    }

    private void update(AlertDialog dialog) {
        int count = 0;
        for (boolean checked : selected) if (checked) count++;
        Button button = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        button.setEnabled(count > 0);
        button.setText(dialog.getContext().getString(R.string.send_count, count));
    }

    private Intent request(Context context) {
        Intent task = new Intent(context, TransferService.class).setAction(action);
        if (TransferService.APPS.equals(action)) {
            List<String> chosen = new ArrayList<>();
            for (int i = 0; i < selected.length; i++) if (selected[i]) chosen.add(ids.get(i));
            return task.putExtra(TransferService.APPS, chosen.toArray(new String[0]));
        }
        ClipData batch = null;
        for (int i = 0; i < selected.length; i++) {
            if (!selected[i]) continue;
            if (batch == null) batch = ClipData.newRawUri("selection", documents.get(i));
            else batch.addItem(new ClipData.Item(documents.get(i)));
        }
        task.setClipData(batch);
        return task.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }
}
