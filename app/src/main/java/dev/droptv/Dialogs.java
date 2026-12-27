package dev.droptv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** All in-app prompts share the Home palette, rounded card and action styles. */
final class Dialogs {
    private Dialogs() {}

    static AlertDialog.Builder prompt(Activity screen, CharSequence title, CharSequence hint) {
        AlertDialog.Builder b = new AlertDialog.Builder(screen, R.style.DropDialog);
        View header = View.inflate(b.getContext(), R.layout.dialog_header, null);
        ((TextView) header.findViewById(R.id.dialog_title)).setText(title);
        TextView subtitle = header.findViewById(R.id.dialog_hint);
        if (hint == null) subtitle.setVisibility(View.GONE);
        else subtitle.setText(hint);
        return b.setCustomTitle(header);
    }

    static AlertDialog show(AlertDialog.Builder builder) {
        AlertDialog dialog = builder.show();
        Window window = dialog.getWindow();
        float density = builder.getContext().getResources().getDisplayMetrics().density;
        int width = builder.getContext().getResources().getConfiguration().screenWidthDp;
        window.setLayout(Math.round(Math.min(width - 32, 440) * density),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ListView list = dialog.getListView();
        if (list != null) {
            list.setDivider(null);
            list.setDividerHeight(0);
            list.setPadding(0, 0, 0, 0);
        }
        TextView body = dialog.findViewById(android.R.id.message);
        if (body != null) {
            body.setTextColor(dialog.getContext().getColor(R.color.muted));
            body.setTextSize(15);
            body.setLineSpacing(3 * density, 1);
        }
        int gap = Math.round(4 * density);
        for (int id : new int[]{AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE}) {
            Button button = dialog.getButton(id);
            if (button == null || button.getVisibility() == View.GONE) continue;
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) button.getLayoutParams();
            params.setMargins(gap, 0, gap, 0);
            button.setLayoutParams(params);
        }
        return dialog;
    }

    static AlertDialog source(Activity screen, IntConsumer choose) {
        AlertDialog.Builder b = prompt(screen, screen.getString(R.string.install),
                screen.getString(R.string.choose_source));
        String[] options = {screen.getString(R.string.phone_apps), screen.getString(R.string.package_files)};
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(b.getContext(), R.layout.source_option,
                android.R.id.text1, options) {
            @Override public View getView(int i, View recycled, ViewGroup parent) {
                View row = super.getView(i, recycled, parent);
                ImageView icon = row.findViewById(R.id.source_icon);
                icon.setImageResource(i == 0 ? R.drawable.ic_package : R.drawable.ic_folder);
                icon.setBackgroundResource(i == 0 ? R.drawable.bg_mint : R.drawable.bg_soft);
                icon.setColorFilter(screen.getColor(i == 0 ? R.color.teal : R.color.accent));
                ((TextView) row.findViewById(android.R.id.text2)).setText(
                        i == 0 ? R.string.phone_hint : R.string.package_hint);
                return row;
            }
        };
        return show(b.setAdapter(adapter, (d, which) -> choose.accept(which))
                .setNegativeButton(R.string.cancel, null));
    }

    static void about(Activity screen, Updates updates) {
        AlertDialog.Builder b = new AlertDialog.Builder(screen, R.style.DropDialog);
        View panel = View.inflate(b.getContext(), R.layout.about, null);
        ((TextView) panel.findViewById(R.id.app_version)).setText(
                screen.getString(R.string.version, Updates.version(screen)));
        CompoundButton auto = panel.findViewById(R.id.auto_check);
        auto.setChecked(updates.automatic());
        auto.setOnCheckedChangeListener((v, checked) -> updates.automatic(checked));
        AlertDialog dialog = show(b.setView(panel).setPositiveButton("Done", null));
        panel.findViewById(R.id.creator).setOnClickListener(v -> {
            try {
                screen.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://tanish.digital/")));
            } catch (ActivityNotFoundException e) {
                dialog.dismiss();
                notice(screen, "No browser available", "Visit https://tanish.digital/ in a browser.");
            }
        });
        panel.findViewById(R.id.check_now).setOnClickListener(v -> {
            dialog.dismiss();
            updates.checkNow();
        });
    }

    static void notice(Activity screen, String title, String body) {
        show(prompt(screen, title, null).setMessage(body).setPositiveButton(android.R.string.ok, null));
    }
}
