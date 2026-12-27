package dev.droptv;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

final class LogPanel {
    static final int EXPORT = 103;
    private final Activity screen;
    private final TextView text;
    private final ScrollView scroll;
    private int rendered = -1;
    private boolean scheduled;

    LogPanel(Activity screen) {
        this.screen = screen;
        text = screen.findViewById(R.id.log_text);
        scroll = screen.findViewById(R.id.log_scroll);
        screen.findViewById(R.id.copy).setOnClickListener(v -> {
            ClipboardManager clipboard = screen.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("DropTV logs", TransferService.LOG.snapshot()));
            if (Build.VERSION.SDK_INT < 33) toast("Logs copied");
        });
        screen.findViewById(R.id.clear).setOnClickListener(v ->
                Dialogs.show(Dialogs.prompt(screen, "Clear all logs?", "This removes the activity history on this phone.")
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton("Clear", (d, which) -> {
                            TransferService.LOG.clear();
                            render();
                        })));
        screen.findViewById(R.id.export).setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                    .putExtra(Intent.EXTRA_TITLE, "DropTV-" + LocalDate.now() + ".txt");
            screen.startActivityForResult(intent, EXPORT);
        });
    }

    void export(Uri uri) {
        String content = TransferService.LOG.snapshot();
        new Thread(() -> {
            try (OutputStream out = screen.getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException();
                out.write(content.getBytes(StandardCharsets.UTF_8));
            } catch (Exception error) {
                screen.runOnUiThread(() -> toast("Couldn’t save the log file."));
                return;
            }
            screen.runOnUiThread(() -> toast("Logs exported"));
        }, "Export logs").start();
    }

    // Coalesce a burst of shell output into one text layout, without delaying ADB.
    void scheduleRefresh() {
        if (scheduled || rendered == TransferService.LOG.version()) return;
        scheduled = true;
        text.postDelayed(() -> {
            scheduled = false;
            if (text.isShown()) render();
        }, 100);
    }

    void render() {
        EventLog log = TransferService.LOG;
        if (rendered == log.version()) return;
        rendered = log.version();
        String content = log.snapshot();
        boolean empty = content.isEmpty();
        screen.findViewById(R.id.empty).setVisibility(empty ? View.VISIBLE : View.GONE);
        for (int id : new int[]{R.id.copy, R.id.export, R.id.clear}) {
            View control = screen.findViewById(id);
            control.setEnabled(!empty);
            control.setAlpha(empty ? 0.45f : 1f);
        }
        boolean follow = !scroll.canScrollVertically(1);
        SpannableString styled = new SpannableString(content);
        for (int i = 0; i < content.length();) {
            int end = content.indexOf('\n', i);
            if (end < 0) break;
            if (end >= i + 10 && content.charAt(i + 2) == ':' && content.charAt(i + 5) == ':') {
                tint(styled, i, i + 8, R.color.muted);
                if (content.startsWith("$ adb ", i + 10)) tint(styled, i + 10, end, R.color.accent);
                if (content.startsWith("Error", i + 10)) tint(styled, i + 10, end, R.color.danger);
            }
            i = end + 1;
        }
        text.setText(styled);
        if (follow) scroll.post(() -> scroll.scrollTo(0, text.getBottom()));
    }

    private void tint(SpannableString text, int start, int end, int color) {
        text.setSpan(new ForegroundColorSpan(screen.getColor(color)), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void toast(String message) {
        Toast.makeText(screen.getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }
}
